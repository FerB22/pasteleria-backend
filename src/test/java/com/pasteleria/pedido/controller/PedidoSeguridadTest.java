package com.pasteleria.pedido.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pasteleria.usuario.UsuarioApplication;
import com.pasteleria.usuario.model.Usuario;
import com.pasteleria.usuario.security.JwtService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de seguridad de los endpoints de pedidos.
 * Verifican que VENDEDOR solo consulte pedidos y que las modificaciones queden para ADMIN.
 */
@SpringBootTest(classes = UsuarioApplication.class)
@AutoConfigureMockMvc
@Transactional
class PedidoSeguridadTest {

    private static final String JSON_PEDIDO = """
            {
              "usuarioId": 2,
              "total": 0,
              "descuentoAplicado": 0,
              "direccionDespacho": "Av. Prueba 123, Santiago",
              "metodoPago": "EFECTIVO"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("VENDEDOR puede listar pedidos y consultar el detalle")
    void vendedorPuedeConsultarPedidos() throws Exception {
        String autorizacion = bearer("VENDEDOR", 4L);

        mockMvc.perform(get("/api/v1/pedidos")
                        .header(HttpHeaders.AUTHORIZATION, autorizacion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        mockMvc.perform(get("/api/pedidos")
                        .header(HttpHeaders.AUTHORIZATION, autorizacion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        mockMvc.perform(get("/api/v1/pedidos/1")
                        .header(HttpHeaders.AUTHORIZATION, autorizacion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
    }

    @ParameterizedTest(name = "{0} no puede modificar estado ni eliminar en {1}")
    @CsvSource({
            "VENDEDOR, /api/v1/pedidos",
            "VENDEDOR, /api/pedidos",
            "CLIENTE, /api/v1/pedidos",
            "CLIENTE, /api/pedidos"
    })
    @DisplayName("VENDEDOR y CLIENTE reciben 403 al modificar o eliminar pedidos")
    void rolesSinPermisoNoPuedenModificarNiEliminar(String rol, String base) throws Exception {
        String autorizacion = bearer(rol, rol.equals("VENDEDOR") ? 4L : 2L);

        mockMvc.perform(patch(base + "/1/estado")
                        .param("estado", "EN_PREPARACION")
                        .header(HttpHeaders.AUTHORIZATION, autorizacion))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete(base + "/1")
                        .header(HttpHeaders.AUTHORIZATION, autorizacion))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ADMIN puede actualizar el estado de un pedido")
    void adminPuedeActualizarEstado() throws Exception {
        mockMvc.perform(patch("/api/v1/pedidos/1/estado")
                        .param("estado", "EN_PREPARACION")
                        .header(HttpHeaders.AUTHORIZATION, bearer("ADMIN", 1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_PREPARACION"));
    }

    @Test
    @DisplayName("ADMIN puede crear y eliminar un pedido")
    void adminPuedeCrearYEliminarPedido() throws Exception {
        String autorizacion = bearer("ADMIN", 1L);

        MvcResult creado = mockMvc.perform(post("/api/v1/pedidos")
                        .header(HttpHeaders.AUTHORIZATION, autorizacion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_PEDIDO))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode cuerpo = objectMapper.readTree(creado.getResponse().getContentAsString(StandardCharsets.UTF_8));
        long id = cuerpo.get("id").asLong();

        mockMvc.perform(delete("/api/v1/pedidos/" + id)
                        .header(HttpHeaders.AUTHORIZATION, autorizacion))
                .andExpect(status().isNoContent());
    }

    private String bearer(String rol, Long id) {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setEmail(rol.toLowerCase(Locale.ROOT) + "@seguridad.test");
        usuario.setRol(rol);
        return "Bearer " + jwtService.generarToken(usuario);
    }
}
