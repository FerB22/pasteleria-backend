package com.pasteleria.detalle_pedido.service;

import com.pasteleria.detalle_pedido.model.DetallePedido;
import com.pasteleria.detalle_pedido.model.DetallePedidoRequest;
import com.pasteleria.detalle_pedido.repository.DetallePedidoRepository;
import com.pasteleria.pedido.model.EstadoPedido;
import com.pasteleria.pedido.model.Pedido;
import com.pasteleria.pedido.repository.PedidoRepository;
import com.pasteleria.producto.model.Producto;
import com.pasteleria.producto.repository.ProductoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class DetallePedidoService {

    private final DetallePedidoRepository detallePedidoRepository;
    private final PedidoRepository pedidoRepository;
    private final ProductoRepository productoRepository;

    public DetallePedidoService(DetallePedidoRepository detallePedidoRepository,
                                PedidoRepository pedidoRepository,
                                ProductoRepository productoRepository) {
        this.detallePedidoRepository = detallePedidoRepository;
        this.pedidoRepository = pedidoRepository;
        this.productoRepository = productoRepository;
    }

    // 1. Ver todas las líneas de un pedido
    public List<DetallePedido> obtenerPorPedido(Long pedidoId) {
        if (!pedidoRepository.existsById(pedidoId)) {
            throw new IllegalArgumentException("Pedido no encontrado con ID: " + pedidoId);
        }
        return detallePedidoRepository.findByPedidoId(pedidoId);
    }

    // 2. Ver una línea por su ID
    public DetallePedido obtenerPorId(Long id) {
        return detallePedidoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Detalle no encontrado con ID: " + id));
    }

    // 3. Agregar un producto a un pedido
    @Transactional
    public DetallePedido agregarDetalle(DetallePedidoRequest request) {
        // 3.1 Buscar el pedido
        Pedido pedido = pedidoRepository.findById(request.getPedidoId())
                .orElseThrow(() -> new IllegalArgumentException("Pedido no encontrado con ID: " + request.getPedidoId()));

        // 3.2 a 3.6 en agregarLinea (también la usa el checkout)
        DetallePedido guardado = agregarLinea(pedido, request.getProductoId(),
                request.getCantidad(), request.getDedicatoria());

        // 3.7 Actualizar el total del pedido
        recalcularTotal(pedido);
        return guardado;
    }

    /**
     * Agrega una línea a un pedido ya cargado: revisa estado y stock, toma el precio
     * de la base de datos y descuenta el stock. No recalcula el total: lo hace quien la llama
     */
    @Transactional
    public DetallePedido agregarLinea(Pedido pedido, Long productoId, Integer cantidad, String dedicatoria) {
        // 3.2 Solo se pueden agregar productos a pedidos pendientes
        if (pedido.getEstado() != EstadoPedido.PENDIENTE) {
            throw new IllegalStateException("Solo se pueden modificar pedidos en estado PENDIENTE");
        }

        // 3.3 Buscar el producto y revisar la cantidad
        Producto producto = productoRepository.findById(productoId)
                .orElseThrow(() -> new IllegalArgumentException("Producto no encontrado con ID: " + productoId));
        if (cantidad == null || cantidad < 1) {
            throw new IllegalStateException("La cantidad de " + producto.getNombre() + " debe ser al menos 1");
        }

        // 3.4 Revisar stock
        if (producto.getStock() < cantidad) {
            throw new IllegalStateException("Stock insuficiente de " + producto.getNombre()
                    + ". Disponible: " + producto.getStock());
        }

        // 3.5 Armar la línea con el precio del producto (no del frontend)
        DetallePedido detalle = new DetallePedido();
        detalle.setPedido(pedido);
        detalle.setProducto(producto);
        detalle.setCantidad(cantidad);
        detalle.setPrecioUnitario(producto.getPrecio());
        detalle.setSubtotal(producto.getPrecio() * cantidad);
        detalle.setDedicatoria(dedicatoria != null && !dedicatoria.isBlank() ? dedicatoria.trim() : null);

        // 3.6 Descontar stock y guardar la línea
        producto.setStock(producto.getStock() - cantidad);
        productoRepository.save(producto);
        return detallePedidoRepository.save(detalle);
    }

    // 3b. Agregar todo el carrito de una vez; si una línea falla, se revierte toda la transacción
    @Transactional
    public List<DetallePedido> agregarVarios(List<DetallePedidoRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            throw new IllegalStateException("El carrito no tiene productos");
        }
        List<DetallePedido> guardados = new ArrayList<>();
        for (DetallePedidoRequest r : requests) {
            guardados.add(agregarDetalle(r));
        }
        return guardados;
    }

    // 4. Quitar una línea del pedido
    @Transactional
    public void eliminarDetalle(Long id) {
        DetallePedido detalle = obtenerPorId(id);
        Pedido pedido = detalle.getPedido();

        if (pedido.getEstado() != EstadoPedido.PENDIENTE) {
            throw new IllegalStateException("Solo se pueden modificar pedidos en estado PENDIENTE");
        }

        // Devolver el stock al producto
        Producto producto = detalle.getProducto();
        producto.setStock(producto.getStock() + detalle.getCantidad());
        productoRepository.save(producto);

        detallePedidoRepository.delete(detalle);
        recalcularTotal(pedido);
    }

    /**
     * 5. Calcula el total del pedido:
     * suma de líneas - torta gratis - porcentaje de descuento + despacho
     * Es pública porque el checkout la usa al terminar de agregar las líneas
     */
    public void recalcularTotal(Pedido pedido) {
        List<DetallePedido> detalles = detallePedidoRepository.findByPedidoId(pedido.getId());

        int suma = 0;
        for (DetallePedido d : detalles) {
            suma += d.getSubtotal();
        }

        int descuentoTorta = pedido.getDescuentoTorta() != null ? pedido.getDescuentoTorta() : 0;
        int base = Math.max(0, suma - descuentoTorta);

        int porcentaje = pedido.getDescuentoAplicado() != null ? pedido.getDescuentoAplicado() : 0;
        int descuentoMonto = (int) Math.round(base * porcentaje / 100.0);

        int despacho = pedido.getCostoDespacho() != null ? pedido.getCostoDespacho() : 0;

        pedido.setTotal(base - descuentoMonto + despacho);
        pedidoRepository.save(pedido);
    }
}
