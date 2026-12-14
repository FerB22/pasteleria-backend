package com.pasteleria.producto.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pasteleria.usuario.UsuarioApplication;
import com.pasteleria.usuario.model.Usuario;
import com.pasteleria.usuario.security.JwtService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de seguridad de los endpoints de productos.
 * Verifican que la escritura quede reservada a ADMIN y que VENDEDOR conserve solo lectura.
 */
@SpringBootTest(classes = UsuarioApplication.class)
@AutoConfigureMockMvc
@Transactional
class ProductoSeguridadTest {

    private static final String JSON_PRODUCTO = """
            {
              "codigo": "%s",
              "nombre": "%s",
              "descripcion": "Producto creado por pruebas de seguridad",
              "precio": %d,
              "stock": %d,
              "categoria": "Pruebas",
              "imagen": "/images/producto-prueba.jpg"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private ObjectMapper objectMapper;

    @ParameterizedTest(name = "{0} no puede crear, actualizar ni eliminar en {1}")
    @CsvSource({
            "VENDEDOR, /api/v1/productos",
            "VENDEDOR, /api/productos",
            "CLIENTE, /api/v1/productos",
            "CLIENTE, /api/productos"
    })
    @DisplayName("VENDEDOR y CLIENTE reciben 403 en las operaciones de escritura de productos")
    void rolesSinPermisoNoPuedenEscribir(String rol, String base) throws Exception {
        String autorizacion = bearer(rol, 4L);

        mockMvc.perform(post(base)
                        .header(HttpHeaders.AUTHORIZATION, autorizacion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_PRODUCTO.formatted("SEC-DENEGADO", "Producto denegado", 10000, 5)))
                .andExpect(status().isForbidden());

        mockMvc.perform(put(base + "/1")
                        .header(HttpHeaders.AUTHORIZATION, autorizacion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_PRODUCTO.formatted("SEC-DENEGADO", "Producto denegado", 10000, 5)))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete(base + "/1")
                        .header(HttpHeaders.AUTHORIZATION, autorizacion))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ADMIN puede crear, actualizar y eliminar productos")
    void adminPuedeCrearActualizarYEliminar() throws Exception {
        String autorizacion = bearer("ADMIN", 1L);
        String codigo = "SEC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);

        MvcResult creado = mockMvc.perform(post("/api/v1/productos")
                        .header(HttpHeaders.AUTHORIZATION, autorizacion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_PRODUCTO.formatted(codigo, "Torta de prueba", 10000, 5)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value(codigo))
                .andReturn();

        JsonNode cuerpo = objectMapper.readTree(creado.getResponse().getContentAsString(StandardCharsets.UTF_8));
        long id = cuerpo.get("id").asLong();

        mockMvc.perform(put("/api/v1/productos/" + id)
                        .header(HttpHeaders.AUTHORIZATION, autorizacion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_PRODUCTO.formatted(codigo, "Torta actualizada", 12000, 4)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Torta actualizada"))
                .andExpect(jsonPath("$.precio").value(12000));

        mockMvc.perform(delete("/api/v1/productos/" + id)
                        .header(HttpHeaders.AUTHORIZATION, autorizacion))
                .andExpect(status().isNoContent());
    }

    @ParameterizedTest(name = "VENDEDOR puede consultar el catálogo en {0}")
    @ValueSource(strings = {"/api/v1/productos", "/api/productos"})
    @DisplayName("VENDEDOR conserva acceso de lectura al catálogo de productos")
    void vendedorPuedeConsultarProductos(String base) throws Exception {
        mockMvc.perform(get(base)
                        .header(HttpHeaders.AUTHORIZATION, bearer("VENDEDOR", 4L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        mockMvc.perform(get(base + "/1")
                        .header(HttpHeaders.AUTHORIZATION, bearer("VENDEDOR", 4L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
    }

    @ParameterizedTest(name = "El catálogo es público en {0}")
    @ValueSource(strings = {"/api/v1/productos", "/api/productos"})
    @DisplayName("GET de productos sigue siendo público sin token")
    void catalogoEsPublicoSinToken(String base) throws Exception {
        mockMvc.perform(get(base))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    private String bearer(String rol, Long id) {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setEmail(rol.toLowerCase(Locale.ROOT) + "@seguridad.test");
        usuario.setRol(rol);
        return "Bearer " + jwtService.generarToken(usuario);
    }
}
