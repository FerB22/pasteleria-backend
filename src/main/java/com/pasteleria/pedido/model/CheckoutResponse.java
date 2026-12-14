package com.pasteleria.pedido.model;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Resultado del checkout: el pedido guardado con el desglose calculado por el servidor
 * No incluye el objeto Usuario, para no enviar su contraseña al navegador
 */
@Schema(description = "Pedido creado por el checkout, con el desglose de montos calculado en el servidor")
public class CheckoutResponse {

    @Schema(example = "5") private Long pedidoId;
    @Schema(example = "PED-0005") private String codigoSeguimiento;
    @Schema(example = "PENDIENTE") private String estado;
    private LocalDateTime fecha;
    @Schema(example = "3") private Long usuarioId;
    @Schema(example = "DESPACHO") private String tipoEntrega;
    @Schema(example = "Av. Siempre Viva 123, Santiago") private String direccionDespacho;
    @Schema(example = "EFECTIVO") private String metodoPago;

    @Schema(description = "Suma de los subtotales de las líneas", example = "95000")
    private int subtotal;

    @Schema(description = "Monto descontado por la torta gratis de cumpleaños (Duoc UC)", example = "0")
    private int descuentoTorta;

    @Schema(description = "Porcentaje de descuento aplicado (50, 10 o 0)", example = "10")
    private int porcentajeDescuento;

    @Schema(example = "Cupón promocional FELICES50 aplicado con éxito")
    private String motivoDescuento;

    @Schema(description = "Monto descontado por el porcentaje", example = "9500")
    private int descuentoMonto;

    @Schema(description = "Costo de despacho (0 si es retiro en tienda)", example = "2500")
    private int costoDespacho;

    @Schema(description = "Total a pagar", example = "88000")
    private int total;

    private List<Linea> lineas = new ArrayList<>();

    // Una línea del pedido tal como quedó guardada
    public static class Linea {
        private Long detalleId;
        private Long productoId;
        private String codigo;
        private String nombre;
        private int cantidad;
        private int precioUnitario;
        private int subtotal;
        private String dedicatoria;

        public Linea(Long detalleId, Long productoId, String codigo, String nombre,
                     int cantidad, int precioUnitario, int subtotal, String dedicatoria) {
            this.detalleId = detalleId;
            this.productoId = productoId;
            this.codigo = codigo;
            this.nombre = nombre;
            this.cantidad = cantidad;
            this.precioUnitario = precioUnitario;
            this.subtotal = subtotal;
            this.dedicatoria = dedicatoria;
        }

        public Long getDetalleId() { return detalleId; }
        public Long getProductoId() { return productoId; }
        public String getCodigo() { return codigo; }
        public String getNombre() { return nombre; }
        public int getCantidad() { return cantidad; }
        public int getPrecioUnitario() { return precioUnitario; }
        public int getSubtotal() { return subtotal; }
        public String getDedicatoria() { return dedicatoria; }
    }

    // Getters y Setters
    public Long getPedidoId() { return pedidoId; }
    public void setPedidoId(Long pedidoId) { this.pedidoId = pedidoId; }

    public String getCodigoSeguimiento() { return codigoSeguimiento; }
    public void setCodigoSeguimiento(String codigoSeguimiento) { this.codigoSeguimiento = codigoSeguimiento; }

    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }

    public LocalDateTime getFecha() { return fecha; }
    public void setFecha(LocalDateTime fecha) { this.fecha = fecha; }

    public Long getUsuarioId() { return usuarioId; }
    public void setUsuarioId(Long usuarioId) { this.usuarioId = usuarioId; }

    public String getTipoEntrega() { return tipoEntrega; }
    public void setTipoEntrega(String tipoEntrega) { this.tipoEntrega = tipoEntrega; }

    public String getDireccionDespacho() { return direccionDespacho; }
    public void setDireccionDespacho(String direccionDespacho) { this.direccionDespacho = direccionDespacho; }

    public String getMetodoPago() { return metodoPago; }
    public void setMetodoPago(String metodoPago) { this.metodoPago = metodoPago; }

    public int getSubtotal() { return subtotal; }
    public void setSubtotal(int subtotal) { this.subtotal = subtotal; }

    public int getDescuentoTorta() { return descuentoTorta; }
    public void setDescuentoTorta(int descuentoTorta) { this.descuentoTorta = descuentoTorta; }

    public int getPorcentajeDescuento() { return porcentajeDescuento; }
    public void setPorcentajeDescuento(int porcentajeDescuento) { this.porcentajeDescuento = porcentajeDescuento; }

    public String getMotivoDescuento() { return motivoDescuento; }
    public void setMotivoDescuento(String motivoDescuento) { this.motivoDescuento = motivoDescuento; }

    public int getDescuentoMonto() { return descuentoMonto; }
    public void setDescuentoMonto(int descuentoMonto) { this.descuentoMonto = descuentoMonto; }

    public int getCostoDespacho() { return costoDespacho; }
    public void setCostoDespacho(int costoDespacho) { this.costoDespacho = costoDespacho; }

    public int getTotal() { return total; }
    public void setTotal(int total) { this.total = total; }

    public List<Linea> getLineas() { return lineas; }
    public void setLineas(List<Linea> lineas) { this.lineas = lineas; }
}
