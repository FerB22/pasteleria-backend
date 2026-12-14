package com.pasteleria.pedido.repository;

import com.pasteleria.pedido.model.Pedido;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface PedidoRepository extends JpaRepository<Pedido, Long> {
    List<Pedido> findByUsuarioId(Long usuarioId);

    // ¿El usuario ya canjeó la torta gratis entre estas dos fechas? (una vez por año)
    boolean existsByUsuarioIdAndDescuentoTortaGreaterThanAndFechaPedidoBetween(
            Long usuarioId, Integer monto, LocalDateTime desde, LocalDateTime hasta);
}