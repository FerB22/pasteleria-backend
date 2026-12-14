package com.pasteleria.pedido.service;

import com.pasteleria.detalle_pedido.model.DetallePedido;
import com.pasteleria.detalle_pedido.repository.DetallePedidoRepository;
import com.pasteleria.detalle_pedido.service.DetallePedidoService;
import com.pasteleria.pedido.model.CheckoutRequest;
import com.pasteleria.pedido.model.CheckoutResponse;
import com.pasteleria.pedido.model.Pedido;
import com.pasteleria.pedido.repository.PedidoRepository;
import com.pasteleria.producto.model.Producto;
import com.pasteleria.producto.repository.ProductoRepository;
import com.pasteleria.usuario.model.Usuario;
import com.pasteleria.usuario.repository.UsuarioRepository;
import com.pasteleria.usuario.service.UsuarioService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Reglas de negocio del checkout, sin base de datos:
 * descuentos calculados en el servidor, despacho, torta gratis Duoc UC y stock
 * Los repositorios son simulados; UsuarioService y DetallePedidoService son reales
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PedidoCheckoutServiceTest {

    @Mock
    private PedidoRepository pedidoRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private ProductoRepository productoRepository;

    @Mock
    private DetallePedidoRepository detallePedidoRepository;

    private PedidoService pedidoService;

    // Líneas "guardadas" en la base simulada
    private final List<DetallePedido> lineasGuardadas = new ArrayList<>();

    private Producto torta;
    private Producto tortaBarata;
    private Producto mousse;

    @BeforeEach
    void preparar() {
        UsuarioService usuarioService = new UsuarioService(usuarioRepository, null);
        DetallePedidoService detalleService =
                new DetallePedidoService(detallePedidoRepository, pedidoRepository, productoRepository);
        pedidoService = new PedidoService(pedidoRepository, usuarioRepository, usuarioService, detalleService);

        torta = producto(1L, "Torta Cuadrada de Chocolate", 45000, 10);
        tortaBarata = producto(2L, "Torta Circular de Vainilla", 40000, 10);
        mousse = producto(3L, "Mousse de Chocolate", 5000, 2);

        // Al guardar un pedido nuevo se le asigna el ID 100
        when(pedidoRepository.save(any(Pedido.class))).thenAnswer(inv -> {
            Pedido p = inv.getArgument(0);
            if (p.getId() == null) p.setId(100L);
            return p;
        });
        when(detallePedidoRepository.save(any(DetallePedido.class))).thenAnswer(inv -> {
            DetallePedido d = inv.getArgument(0);
            d.setId((long) lineasGuardadas.size() + 1);
            lineasGuardadas.add(d);
            return d;
        });
        when(detallePedidoRepository.findByPedidoId(100L)).thenReturn(lineasGuardadas);
        when(pedidoRepository.existsByUsuarioIdAndDescuentoTortaGreaterThanAndFechaPedidoBetween(
                anyLong(), anyInt(), any(), any())).thenReturn(false);
    }

    @Test
    @DisplayName("Cliente de 50 años o más: 50 % calculado en el servidor, más despacho")
    void descuentoPorEdad() {
        Usuario marta = usuario(2L, "marta@gmail.com", LocalDate.now().minusYears(58));

        CheckoutResponse r = pedidoService.checkout(
                pedido("DESPACHO", null, false, item(1L, 2), item(3L, 1)), marta.getId());

        assertEquals(95000, r.getSubtotal());
        assertEquals(50, r.getPorcentajeDescuento());
        assertEquals(47500, r.getDescuentoMonto());
        assertEquals(2500, r.getCostoDespacho());
        assertEquals(50000, r.getTotal());
        assertEquals(8, torta.getStock());
    }

    @Test
    @DisplayName("Cupón FELICES50 da 10 % y el retiro en tienda no cobra despacho")
    void cuponYRetiro() {
        Usuario joven = usuario(5L, "joven@gmail.com", LocalDate.of(2000, 1, 1));

        CheckoutResponse r = pedidoService.checkout(
                pedido("RETIRO", "felices50", false, item(3L, 2)), joven.getId());

        assertEquals(10, r.getPorcentajeDescuento());
        assertEquals(0, r.getCostoDespacho());
        assertEquals(9000, r.getTotal());
        assertTrue(r.getDireccionDespacho().startsWith("Retiro en tienda"));
    }

    @Test
    @DisplayName("Un cupón inventado no da descuento")
    void cuponFalso() {
        Usuario joven = usuario(5L, "joven@gmail.com", LocalDate.of(2000, 1, 1));

        CheckoutResponse r = pedidoService.checkout(
                pedido("RETIRO", "GRATIS100", false, item(3L, 1)), joven.getId());

        assertEquals(0, r.getPorcentajeDescuento());
        assertEquals(5000, r.getTotal());
    }

    @Test
    @DisplayName("Torta gratis Duoc UC en el mes de cumpleaños: descuenta la torta más barata")
    void tortaGratisDuoc() {
        Usuario duoc = usuario(3L, "f.barra@alumnos.duoc.cl", LocalDate.now().minusYears(23));

        CheckoutResponse r = pedidoService.checkout(
                pedido("RETIRO", null, true, item(1L, 1), item(2L, 1)), duoc.getId());

        assertEquals(40000, r.getDescuentoTorta());
        assertEquals(45000, r.getTotal());
    }

    @Test
    @DisplayName("Torta gratis rechazada si ya se canjeó este año")
    void tortaYaCanjeada() {
        Usuario duoc = usuario(3L, "f.barra@alumnos.duoc.cl", LocalDate.now().minusYears(23));
        when(pedidoRepository.existsByUsuarioIdAndDescuentoTortaGreaterThanAndFechaPedidoBetween(
                eq(3L), anyInt(), any(), any())).thenReturn(true);

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> pedidoService.checkout(
                pedido("RETIRO", null, true, item(1L, 1)), duoc.getId()));
        assertTrue(e.getMessage().contains("ya fue canjeada"));
    }

    @Test
    @DisplayName("Torta gratis rechazada fuera del mes de cumpleaños o sin correo Duoc")
    void tortaNoCorresponde() {
        LocalDate otroMes = LocalDate.now().minusYears(23).plusMonths(1);
        Usuario duocOtroMes = usuario(6L, "x@duocuc.cl", otroMes);
        Usuario noDuoc = usuario(7L, "x@gmail.com", LocalDate.now().minusYears(23));

        assertThrows(IllegalStateException.class, () -> pedidoService.checkout(
                pedido("RETIRO", null, true, item(1L, 1)), duocOtroMes.getId()));
        assertThrows(IllegalStateException.class, () -> pedidoService.checkout(
                pedido("RETIRO", null, true, item(1L, 1)), noDuoc.getId()));
    }

    @Test
    @DisplayName("Stock insuficiente lanza error (el controlador responde 409 y se hace rollback)")
    void stockInsuficiente() {
        Usuario joven = usuario(5L, "joven@gmail.com", LocalDate.of(2000, 1, 1));

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> pedidoService.checkout(
                pedido("RETIRO", null, false, item(3L, 99)), joven.getId()));
        assertTrue(e.getMessage().startsWith("Stock insuficiente"));
    }

    @Test
    @DisplayName("Despacho sin dirección o método de pago desconocido devuelve 400")
    void datosInvalidos() {
        Usuario joven = usuario(5L, "joven@gmail.com", LocalDate.of(2000, 1, 1));

        CheckoutRequest sinDireccion = pedido("DESPACHO", null, false, item(3L, 1));
        sinDireccion.setDireccionDespacho(" ");
        assertThrows(ResponseStatusException.class, () -> pedidoService.checkout(sinDireccion, joven.getId()));

        CheckoutRequest pagoMalo = pedido("RETIRO", null, false, item(3L, 1));
        pagoMalo.setMetodoPago("BITCOIN");
        assertThrows(ResponseStatusException.class, () -> pedidoService.checkout(pagoMalo, joven.getId()));
    }

    // Ayudas para armar los datos de prueba

    private Usuario usuario(Long id, String email, LocalDate nacimiento) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setEmail(email);
        u.setFechaNacimiento(nacimiento);
        when(usuarioRepository.findById(id)).thenReturn(Optional.of(u));
        return u;
    }

    private Producto producto(Long id, String nombre, int precio, int stock) {
        Producto p = new Producto();
        p.setId(id);
        p.setNombre(nombre);
        p.setPrecio(precio);
        p.setStock(stock);
        when(productoRepository.findById(id)).thenReturn(Optional.of(p));
        return p;
    }

    private CheckoutRequest.Item item(Long productoId, int cantidad) {
        CheckoutRequest.Item i = new CheckoutRequest.Item();
        i.setProductoId(productoId);
        i.setCantidad(cantidad);
        return i;
    }

    private CheckoutRequest pedido(String tipoEntrega, String cupon, boolean torta, CheckoutRequest.Item... items) {
        CheckoutRequest r = new CheckoutRequest();
        r.setTipoEntrega(tipoEntrega);
        r.setDireccionDespacho("Av. Prueba 123");
        r.setMetodoPago("EFECTIVO");
        r.setCupon(cupon);
        r.setCanjearTortaCumpleanos(torta);
        r.setItems(List.of(items));
        return r;
    }
}
