package com.pasteleria.pedido.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Datos que envía el frontend al pagar el carrito
 * No trae precios, totales ni porcentajes de descuento: el servidor los calcula
 * Si el navegador agrega campos como "descuentoAplicado" o "total", se ignoran
 */
@Schema(description = "Compra completa enviada desde el checkout (sin precios ni descuentos)")
public class CheckoutRequest {

    // Opcional: si no viene, se usa el usuario del token. Un cliente solo puede comprar para sí mismo
    @Schema(description = "ID del usuario que compra. Si se omite, se toma del token JWT", example = "3")
    private Long usuarioId;

    @NotBlank(message = "El tipo de entrega es obligatorio")
    @Schema(description = "DESPACHO (con costo de envío) o RETIRO (en tienda, sin costo)",
            example = "DESPACHO", allowableValues = {"DESPACHO", "RETIRO"})
    private String tipoEntrega;

    @Schema(description = "Dirección de despacho. Obligatoria si el tipo de entrega es DESPACHO",
            example = "Av. Siempre Viva 123, Santiago")
    private String direccionDespacho;

    @NotBlank(message = "El método de pago es obligatorio")
    @Schema(description = "Método de pago", example = "EFECTIVO",
            allowableValues = {"EFECTIVO", "TARJETA", "TRANSFERENCIA"})
    private String metodoPago;

    @Schema(description = "Cupón opcional. Hoy solo existe FELICES50 (10 %)", example = "FELICES50")
    private String cupon;

    @Schema(description = "true si el cliente quiere canjear su torta gratis de cumpleaños (Duoc UC)",
            example = "false")
    private boolean canjearTortaCumpleanos;

    @NotEmpty(message = "El carrito no tiene productos")
    @Valid
    @Schema(description = "Productos del carrito")
    private List<Item> items;

    // Una línea del carrito: producto, cantidad y dedicatoria (sin precio)
    @Schema(description = "Producto del carrito")
    public static class Item {

        @NotNull(message = "El ID del producto es obligatorio")
        @Schema(description = "ID del producto en el backend", example = "1")
        private Long productoId;

        @NotNull(message = "La cantidad es obligatoria")
        @Min(value = 1, message = "La cantidad debe ser al menos 1")
        @Schema(description = "Cantidad de unidades", example = "2")
        private Integer cantidad;

        @Size(max = 255, message = "La dedicatoria no debe superar los 255 caracteres")
        @Schema(description = "Mensaje para la torta (opcional)", example = "Feliz cumpleaños")
        private String dedicatoria;

        public Long getProductoId() { return productoId; }
        public void setProductoId(Long productoId) { this.productoId = productoId; }

        public Integer getCantidad() { return cantidad; }
        public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }

        public String getDedicatoria() { return dedicatoria; }
        public void setDedicatoria(String dedicatoria) { this.dedicatoria = dedicatoria; }
    }

    // Getters y Setters
    public Long getUsuarioId() { return usuarioId; }
    public void setUsuarioId(Long usuarioId) { this.usuarioId = usuarioId; }

    public String getTipoEntrega() { return tipoEntrega; }
    public void setTipoEntrega(String tipoEntrega) { this.tipoEntrega = tipoEntrega; }

    public String getDireccionDespacho() { return direccionDespacho; }
    public void setDireccionDespacho(String direccionDespacho) { this.direccionDespacho = direccionDespacho; }

    public String getMetodoPago() { return metodoPago; }
    public void setMetodoPago(String metodoPago) { this.metodoPago = metodoPago; }

    public String getCupon() { return cupon; }
    public void setCupon(String cupon) { this.cupon = cupon; }

    public boolean isCanjearTortaCumpleanos() { return canjearTortaCumpleanos; }
    public void setCanjearTortaCumpleanos(boolean canjearTortaCumpleanos) { this.canjearTortaCumpleanos = canjearTortaCumpleanos; }

    public List<Item> getItems() { return items; }
    public void setItems(List<Item> items) { this.items = items; }
}
