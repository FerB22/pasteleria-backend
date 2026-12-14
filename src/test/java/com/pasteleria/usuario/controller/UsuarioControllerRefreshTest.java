package com.pasteleria.usuario.controller;

import com.pasteleria.usuario.model.Usuario;
import com.pasteleria.usuario.security.JwtService;
import com.pasteleria.usuario.security.UsuarioAutenticado;
import com.pasteleria.usuario.service.UsuarioService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para el endpoint /refresh de UsuarioController.
 */
class UsuarioControllerRefreshTest {

    private static final String SECRETO = "clave-de-prueba-con-mas-de-treinta-y-dos-caracteres";

    @Test
    @DisplayName("renovarToken con usuario autenticado vigente devuelve 200 y un nuevo JWT")
    void renovarTokenExitoso() {
        UsuarioService usuarioService = mock(UsuarioService.class);
        JwtService jwtService = new JwtService(SECRETO, 3_600_000);
        UsuarioController controller = new UsuarioController(usuarioService, jwtService);

        Usuario u = new Usuario("20123456-5", "Fernando", "Barra", "f.barra@alumnos.duoc.cl",
                "hash", "+56955667788", LocalDate.of(2003, 10, 15), "CLIENTE");
        u.setId(3L);
        when(usuarioService.obtenerPorId(3L)).thenReturn(u);

        Authentication auth = new UsernamePasswordAuthenticationToken(
                new UsuarioAutenticado(3L, "f.barra@alumnos.duoc.cl", "CLIENTE"),
                null,
                List.of()
        );

        ResponseEntity<?> respuesta = controller.renovarToken(auth);

        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        @SuppressWarnings("unchecked")
        Map<String, Object> cuerpo = (Map<String, Object>) respuesta.getBody();
        assertNotNull(cuerpo);
        assertEquals("Bearer", cuerpo.get("tipo"));
        assertNotNull(cuerpo.get("token"));
        assertEquals(u, cuerpo.get("usuario"));
    }

    @Test
    @DisplayName("renovarToken sin Authentication devuelve 401")
    void renovarTokenSinAutenticacionDevuelve401() {
        UsuarioService usuarioService = mock(UsuarioService.class);
        JwtService jwtService = new JwtService(SECRETO, 3_600_000);
        UsuarioController controller = new UsuarioController(usuarioService, jwtService);

        ResponseEntity<?> respuesta = controller.renovarToken(null);

        assertEquals(HttpStatus.UNAUTHORIZED, respuesta.getStatusCode());
    }

    @Test
    @DisplayName("renovarToken cuando el usuario ya no existe en BD devuelve 401")
    void renovarTokenUsuarioInexistenteDevuelve401() {
        UsuarioService usuarioService = mock(UsuarioService.class);
        JwtService jwtService = new JwtService(SECRETO, 3_600_000);
        UsuarioController controller = new UsuarioController(usuarioService, jwtService);

        when(usuarioService.obtenerPorId(99L)).thenThrow(new IllegalArgumentException("No encontrado"));

        Authentication auth = new UsernamePasswordAuthenticationToken(
                new UsuarioAutenticado(99L, "fantasma@duoc.cl", "CLIENTE"),
                null,
                List.of()
        );

        ResponseEntity<?> respuesta = controller.renovarToken(auth);

        assertEquals(HttpStatus.UNAUTHORIZED, respuesta.getStatusCode());
    }
}
