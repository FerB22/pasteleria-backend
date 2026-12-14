package com.pasteleria.pedido.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pasteleria.pedido.repository.PedidoRepository;
import com.pasteleria.producto.repository.ProductoRepository;
import com.pasteleria.usuario.UsuarioApplication;
import com.pasteleria.usuario.model.Usuario;
import com.pasteleria.usuario.security.JwtService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas del checkout de punta a punta (HTTP + base de datos H2)
 * Usan los datos de data.sql:
 * usuario 2 = Marta (más de 50 años), usuario 3 = Fernando (cliente Duoc)
 * producto 1 = Mil Hojas $22.500, 2 = Selva Negra $24.990, 3 = Pie de Limón $14.500, 4 = Cheesecake $18.900
 *
 * La clase NO lleva @Transactional: así se prueba el rollback real del checkout
 * Usa su propia base en memoria para no ensuciar los datos de las otras pruebas
 */
@SpringBootTest(classes = UsuarioApplication.class)
@AutoConfigureMockMvc
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:checkoutdb;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class CheckoutIntegracionTest {

    private static final String URL = "/api/v1/pedidos/checkout";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private PedidoRepository pedidoRepository;

    @Test
    @DisplayName("Manipular el descuento desde el navegador no cambia lo que cobra el servidor")
    void intentoDeManipularDescuento() throws Exception {
        // Fernando no tiene 50 años ni cupón: el navegador intenta meter 90 % y precio $1
        String json = """
                {
                  "tipoEntrega": "DESPACHO",
                  "direccionDespacho": "Av. Prueba 123, Santiago",
                  "metodoPago": "EFECTIVO",
                  "descuentoAplicado": 90,
                  "porcentajeDescuento": 90,
                  "total": 1,
                  "items": [ { "productoId": 1, "cantidad": 1, "precio": 1, "precioUnitario": 1 } ]
                }
                """;

        mockMvc.perform(post(URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer("CLIENTE", 3L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.usuarioId").value(3))
                .andExpect(jsonPath("$.porcentajeDescuento").value(0))
                .andExpect(jsonPath("$.lineas[0].precioUnitario").value(22500))
                .andExpect(jsonPath("$.subtotal").value(22500))
                .andExpect(jsonPath("$.costoDespacho").value(2500))
                .andExpect(jsonPath("$.total").value(25000));
    }

    @Test
    @DisplayName("Un cliente no puede comprar a nombre de otro usuario")
    void clienteNoCompraPorOtro() throws Exception {
        // Fernando (3) intenta usar a Marta (2) para obtener su 50 %
        String json = """
                {
                  "usuarioId": 2,
                  "tipoEntrega": "RETIRO",
                  "metodoPago": "EFECTIVO",
                  "items": [ { "productoId": 3, "cantidad": 1 } ]
                }
                """;

        mockMvc.perform(post(URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer("CLIENTE", 3L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("El total del checkout coincide con el pedido guardado y con sus líneas")
    void totalesCoinciden() throws Exception {
        // Marta: 2 Selva Negra + 1 Pie de Limón = 64.480; 50 % = 32.240; + despacho 2.500 = 34.740
        String json = """
                {
                  "tipoEntrega": "DESPACHO",
                  "direccionDespacho": "Los Aromos 45, Ñuñoa",
                  "metodoPago": "TARJETA",
                  "items": [
                    { "productoId": 2, "cantidad": 2, "dedicatoria": "Feliz cumpleaños" },
                    { "productoId": 3, "cantidad": 1 }
                  ]
                }
                """;

        String respuesta = mockMvc.perform(post(URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer("CLIENTE", 2L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subtotal").value(64480))
                .andExpect(jsonPath("$.porcentajeDescuento").value(50))
                .andExpect(jsonPath("$.descuentoMonto").value(32240))
                .andExpect(jsonPath("$.costoDespacho").value(2500))
                .andExpect(jsonPath("$.total").value(34740))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        JsonNode checkout = objectMapper.readTree(respuesta);
        long pedidoId = checkout.get("pedidoId").asLong();

        // El pedido guardado tiene el mismo total que vio el cliente
        mockMvc.perform(get("/api/v1/pedidos/" + pedidoId)
                        .header(HttpHeaders.AUTHORIZATION, bearer("CLIENTE", 2L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(checkout.get("total").asInt()))
                .andExpect(jsonPath("$.descuentoAplicado").value(50))
                .andExpect(jsonPath("$.costoDespacho").value(2500));

        // Las líneas guardadas suman el subtotal del checkout
        String detalles = mockMvc.perform(get("/api/v1/detalle-pedidos/pedido/" + pedidoId)
                        .header(HttpHeaders.AUTHORIZATION, bearer("CLIENTE", 2L)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        int suma = 0;
        for (JsonNode linea : objectMapper.readTree(detalles)) {
            suma += linea.get("subtotal").asInt();
        }
        assertEquals(checkout.get("subtotal").asInt(), suma);
    }

    @Test
    @DisplayName("Sin stock suficiente no se guarda nada (ni pedido ni descuento de stock)")
    void stockInsuficienteNoGuardaNada() throws Exception {
        int stockPieAntes = productoRepository.findById(3L).orElseThrow().getStock();
        long pedidosAntes = pedidoRepository.count();

        // El Pie de Limón sí tiene stock, el Cheesecake no: debe deshacerse todo
        String json = """
                {
                  "tipoEntrega": "RETIRO",
                  "metodoPago": "EFECTIVO",
                  "items": [
                    { "productoId": 3, "cantidad": 1 },
                    { "productoId": 4, "cantidad": 999 }
                  ]
                }
                """;

        mockMvc.perform(post(URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer("CLIENTE", 3L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.startsWith("Stock insuficiente")));

        assertEquals(stockPieAntes, productoRepository.findById(3L).orElseThrow().getStock());
        assertEquals(pedidosAntes, pedidoRepository.count());
    }

    @Test
    @DisplayName("Carrito vacío o sin dirección de despacho devuelve 400")
    void datosInvalidos() throws Exception {
        mockMvc.perform(post(URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer("CLIENTE", 3L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipoEntrega\":\"RETIRO\",\"metodoPago\":\"EFECTIVO\",\"items\":[]}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post(URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer("CLIENTE", 3L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipoEntrega\":\"DESPACHO\",\"metodoPago\":\"EFECTIVO\","
                                + "\"items\":[{\"productoId\":3,\"cantidad\":1}]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Sin token no se puede comprar")
    void sinTokenNoCompra() throws Exception {
        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipoEntrega\":\"RETIRO\",\"metodoPago\":\"EFECTIVO\","
                                + "\"items\":[{\"productoId\":3,\"cantidad\":1}]}"))
                .andExpect(status().is4xxClientError());
    }

    private String bearer(String rol, Long id) {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setEmail(rol.toLowerCase(Locale.ROOT) + "@checkout.test");
        usuario.setRol(rol);
        return "Bearer " + jwtService.generarToken(usuario);
    }
}
