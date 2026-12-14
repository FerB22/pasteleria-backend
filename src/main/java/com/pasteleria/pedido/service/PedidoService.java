package com.pasteleria.pedido.service;

import com.pasteleria.detalle_pedido.model.DetallePedido;
import com.pasteleria.detalle_pedido.service.DetallePedidoService;
import com.pasteleria.pedido.model.CheckoutRequest;
import com.pasteleria.pedido.model.CheckoutResponse;
import com.pasteleria.pedido.model.EstadoPedido;
import com.pasteleria.pedido.model.Pedido;
import com.pasteleria.pedido.model.PedidoRequest;
import com.pasteleria.pedido.repository.PedidoRepository;
import com.pasteleria.usuario.model.Usuario;
import com.pasteleria.usuario.repository.UsuarioRepository;
import com.pasteleria.usuario.service.UsuarioService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class PedidoService {

    // Reglas del checkout que no dependen del cliente
    public static final int COSTO_DESPACHO = 2500;
    public static final String DIRECCION_RETIRO = "Retiro en tienda - Av. Providencia 1234";
    private static final Set<String> METODOS_PAGO = Set.of("EFECTIVO", "TARJETA", "TRANSFERENCIA");

    private final PedidoRepository pedidoRepository;
    private final UsuarioRepository usuarioRepository;
    private final UsuarioService usuarioService;
    private final DetallePedidoService detallePedidoService;

    public PedidoService(PedidoRepository pedidoRepository, UsuarioRepository usuarioRepository,
                         UsuarioService usuarioService, DetallePedidoService detallePedidoService) {
        this.pedidoRepository = pedidoRepository;
        this.usuarioRepository = usuarioRepository;
        this.usuarioService = usuarioService;
        this.detallePedidoService = detallePedidoService;
    }

    public List<Pedido> obtenerTodos() {
        return pedidoRepository.findAll();
    }

    public Pedido obtenerPorId(Long id) {
        return pedidoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Pedido no encontrado con ID: " + id));
    }

    public List<Pedido> obtenerPorUsuario(Long usuarioId) {
        return pedidoRepository.findByUsuarioId(usuarioId);
    }

    @Transactional
    public Pedido crearPedido(PedidoRequest request) {
        Usuario usuario = usuarioRepository.findById(request.getUsuarioId())
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado con ID: " + request.getUsuarioId()));

        Pedido pedido = new Pedido();
        pedido.setUsuario(usuario);
        pedido.setTotal(request.getTotal());
        pedido.setDescuentoAplicado(request.getDescuentoAplicado() != null ? request.getDescuentoAplicado() : 0);
        pedido.setDireccionDespacho(request.getDireccionDespacho());
        pedido.setMetodoPago(request.getMetodoPago());

        return pedidoRepository.save(pedido);
    }

    @Transactional
    public Pedido actualizarEstado(Long id, EstadoPedido nuevoEstado) {
        Pedido pedido = obtenerPorId(id);
        pedido.setEstado(nuevoEstado);
        return pedidoRepository.save(pedido);
    }

    public void eliminarPedido(Long id) {
        Pedido pedido = obtenerPorId(id);
        pedidoRepository.delete(pedido);
    }

    /**
     * Checkout: guarda cabecera, líneas y descuento de stock en UNA sola transacción
     * Los montos los calcula el servidor; el navegador solo envía productos y cantidades
     * Si cualquier paso falla, @Transactional deshace todo (no queda pedido ni stock descontado)
     *
     * @param usuarioId usuario que compra, ya validado contra el token en el controlador
     */
    @Transactional
    public CheckoutResponse checkout(CheckoutRequest request, Long usuarioId) {
        // 1. Usuario que compra
        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado con ID: " + usuarioId));

        // 2. Entrega: despacho a domicilio (con costo) o retiro en tienda (gratis)
        String tipoEntrega = request.getTipoEntrega() == null ? "" : request.getTipoEntrega().trim().toUpperCase();
        String direccion;
        int costoDespacho;
        if (tipoEntrega.equals("DESPACHO")) {
            if (request.getDireccionDespacho() == null || request.getDireccionDespacho().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Debe ingresar la dirección de despacho");
            }
            direccion = request.getDireccionDespacho().trim();
            costoDespacho = COSTO_DESPACHO;
        } else if (tipoEntrega.equals("RETIRO")) {
            direccion = DIRECCION_RETIRO;
            costoDespacho = 0;
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El tipo de entrega debe ser DESPACHO o RETIRO");
        }

        // 3. Método de pago permitido
        String metodoPago = request.getMetodoPago() == null ? "" : request.getMetodoPago().trim().toUpperCase();
        if (!METODOS_PAGO.contains(metodoPago)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El método de pago debe ser EFECTIVO, TARJETA o TRANSFERENCIA");
        }

        // 4. Carrito con productos
        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El carrito no tiene productos");
        }

        // 5. Porcentaje de descuento calculado en el servidor (50 % por edad o 10 % por cupón)
        UsuarioService.Descuento descuento = usuarioService.calcularDescuento(usuario, request.getCupon());

        // 6. Cabecera del pedido (el total se calcula al final)
        Pedido pedido = new Pedido();
        pedido.setUsuario(usuario);
        pedido.setDireccionDespacho(direccion);
        pedido.setMetodoPago(metodoPago);
        pedido.setDescuentoAplicado(descuento.porcentaje());
        pedido.setCostoDespacho(costoDespacho);
        pedido.setDescuentoTorta(0);
        pedido.setTotal(0);
        pedido = pedidoRepository.save(pedido);

        // 7. Líneas: cada una revisa stock, toma el precio de la base y descuenta stock
        List<DetallePedido> lineas = new ArrayList<>();
        for (CheckoutRequest.Item item : request.getItems()) {
            lineas.add(detallePedidoService.agregarLinea(
                    pedido, item.getProductoId(), item.getCantidad(), item.getDedicatoria()));
        }

        // 8. Torta gratis de cumpleaños Duoc UC (si el cliente la pidió)
        if (request.isCanjearTortaCumpleanos()) {
            pedido.setDescuentoTorta(calcularTortaGratis(usuario, lineas));
        }

        // 9. Total final: líneas - torta - porcentaje + despacho
        detallePedidoService.recalcularTotal(pedido);

        return armarRespuesta(pedido, lineas, tipoEntrega, descuento.motivo());
    }

    /**
     * Torta gratis Duoc UC: correo institucional, en su mes de cumpleaños y una vez por año
     * Se descuenta el precio de la torta más barata del carrito
     * Si no cumple, se rechaza el pedido para no cobrar distinto a lo que vio el cliente
     */
    private int calcularTortaGratis(Usuario usuario, List<DetallePedido> lineas) {
        if (!usuario.esUsuarioDuoc()) {
            throw new IllegalStateException("La torta gratis es solo para estudiantes y docentes Duoc UC");
        }

        LocalDate hoy = LocalDate.now();
        LocalDate nacimiento = usuario.getFechaNacimiento();
        if (nacimiento == null || nacimiento.getMonthValue() != hoy.getMonthValue()) {
            throw new IllegalStateException("La torta gratis solo se puede canjear en el mes de cumpleaños");
        }

        LocalDateTime inicioAnio = hoy.withDayOfYear(1).atStartOfDay();
        LocalDateTime finAnio = inicioAnio.plusYears(1);
        if (pedidoRepository.existsByUsuarioIdAndDescuentoTortaGreaterThanAndFechaPedidoBetween(
                usuario.getId(), 0, inicioAnio, finAnio)) {
            throw new IllegalStateException("La torta gratis de cumpleaños ya fue canjeada este año");
        }

        int tortaMasBarata = Integer.MAX_VALUE;
        for (DetallePedido linea : lineas) {
            String nombre = linea.getProducto().getNombre();
            if (nombre != null && nombre.toLowerCase().contains("torta")) {
                tortaMasBarata = Math.min(tortaMasBarata, linea.getPrecioUnitario());
            }
        }
        if (tortaMasBarata == Integer.MAX_VALUE) {
            throw new IllegalStateException("Para canjear la torta gratis debe haber una torta en el carrito");
        }
        return tortaMasBarata;
    }

    // Arma la respuesta del checkout sin incluir el objeto Usuario
    private CheckoutResponse armarRespuesta(Pedido pedido, List<DetallePedido> lineas,
                                            String tipoEntrega, String motivoDescuento) {
        int subtotal = 0;
        CheckoutResponse respuesta = new CheckoutResponse();
        for (DetallePedido d : lineas) {
            subtotal += d.getSubtotal();
            respuesta.getLineas().add(new CheckoutResponse.Linea(
                    d.getId(), d.getProducto().getId(), d.getProducto().getCodigo(), d.getProducto().getNombre(),
                    d.getCantidad(), d.getPrecioUnitario(), d.getSubtotal(), d.getDedicatoria()));
        }

        int descuentoTorta = pedido.getDescuentoTorta() != null ? pedido.getDescuentoTorta() : 0;
        int base = Math.max(0, subtotal - descuentoTorta);
        int porcentaje = pedido.getDescuentoAplicado() != null ? pedido.getDescuentoAplicado() : 0;

        respuesta.setPedidoId(pedido.getId());
        respuesta.setCodigoSeguimiento(String.format("PED-%04d", pedido.getId()));
        respuesta.setEstado(pedido.getEstado().name());
        respuesta.setFecha(pedido.getFechaPedido());
        respuesta.setUsuarioId(pedido.getUsuario().getId());
        respuesta.setTipoEntrega(tipoEntrega);
        respuesta.setDireccionDespacho(pedido.getDireccionDespacho());
        respuesta.setMetodoPago(pedido.getMetodoPago());
        respuesta.setSubtotal(subtotal);
        respuesta.setDescuentoTorta(descuentoTorta);
        respuesta.setPorcentajeDescuento(porcentaje);
        respuesta.setMotivoDescuento(motivoDescuento);
        respuesta.setDescuentoMonto((int) Math.round(base * porcentaje / 100.0));
        respuesta.setCostoDespacho(pedido.getCostoDespacho() != null ? pedido.getCostoDespacho() : 0);
        respuesta.setTotal(pedido.getTotal());
        return respuesta;
    }
}
