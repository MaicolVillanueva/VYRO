package com.vyro.app.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "detalle_recepcion")
public class DetalleRecepcion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle_recepcion")
    private Integer idDetalleRecepcion;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_recepcion", nullable = false)
    private RecepcionCompra recepcion;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_detalle_compra", nullable = false)
    private DetalleOrdenCompra detalleCompra;

    @Column(name = "cantidad_recibida", nullable = false, precision = 18, scale = 8)
    private BigDecimal cantidadRecibida;

    public Integer getIdDetalleRecepcion() { return idDetalleRecepcion; }
    public RecepcionCompra getRecepcion() { return recepcion; }
    public void setRecepcion(RecepcionCompra recepcion) { this.recepcion = recepcion; }
    public DetalleOrdenCompra getDetalleCompra() { return detalleCompra; }
    public void setDetalleCompra(DetalleOrdenCompra detalleCompra) { this.detalleCompra = detalleCompra; }
    public BigDecimal getCantidadRecibida() { return cantidadRecibida; }
    public void setCantidadRecibida(BigDecimal cantidadRecibida) { this.cantidadRecibida = cantidadRecibida; }
}