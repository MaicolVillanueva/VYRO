package com.vyro.app.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Separa unidades de stock terminado para una línea de pedido. No descuenta el
 * stock físico; el descuento real ocurre recién al entregar o vender.
 */
@Entity
@Table(name = "reserva_stock_producto")
public class ReservaStockProducto {
    public static final String ESTADO_ACTIVA = "ACTIVA";
    public static final String ESTADO_CONSUMIDA = "CONSUMIDA";
    public static final String ESTADO_LIBERADA = "LIBERADA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_reserva")
    private Long idReserva;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_detalle_pedido", nullable = false)
    private DetallePedido detallePedido;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_variante", nullable = false)
    private ProductoVariante variante;

    @Column(nullable = false)
    private Integer cantidad;

    @Column(nullable = false, length = 20)
    private String estado = ESTADO_ACTIVA;

    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion = LocalDateTime.now();

    @Column(name = "fecha_actualizacion", nullable = false)
    private LocalDateTime fechaActualizacion = LocalDateTime.now();

    @Column(name = "fecha_liberacion")
    private LocalDateTime fechaLiberacion;

    @Column(name = "motivo_liberacion", length = 300)
    private String motivoLiberacion;

    public Long getIdReserva() { return idReserva; }
    public DetallePedido getDetallePedido() { return detallePedido; }
    public void setDetallePedido(DetallePedido detallePedido) { this.detallePedido = detallePedido; }
    public ProductoVariante getVariante() { return variante; }
    public void setVariante(ProductoVariante variante) { this.variante = variante; }
    public Integer getCantidad() { return cantidad; }
    public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public LocalDateTime getFechaCreacion() { return fechaCreacion; }
    public void setFechaCreacion(LocalDateTime fechaCreacion) { this.fechaCreacion = fechaCreacion; }
    public LocalDateTime getFechaActualizacion() { return fechaActualizacion; }
    public void setFechaActualizacion(LocalDateTime fechaActualizacion) { this.fechaActualizacion = fechaActualizacion; }
    public LocalDateTime getFechaLiberacion() { return fechaLiberacion; }
    public void setFechaLiberacion(LocalDateTime fechaLiberacion) { this.fechaLiberacion = fechaLiberacion; }
    public String getMotivoLiberacion() { return motivoLiberacion; }
    public void setMotivoLiberacion(String motivoLiberacion) { this.motivoLiberacion = motivoLiberacion; }
}
