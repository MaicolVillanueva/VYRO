package com.vyro.app.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "detalle_defecto")
public class DetalleDefecto {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle_defecto")
    private Integer idDetalleDefecto;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_control", nullable = false)
    private ControlCalidad control;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_tipo_defecto", nullable = false)
    private TipoDefecto tipoDefecto;

    @Column(nullable = false)
    private Integer cantidad;

    @Column(length = 300)
    private String observacion;

    public Integer getIdDetalleDefecto() { return idDetalleDefecto; }
    public ControlCalidad getControl() { return control; }
    public void setControl(ControlCalidad control) { this.control = control; }
    public TipoDefecto getTipoDefecto() { return tipoDefecto; }
    public void setTipoDefecto(TipoDefecto tipoDefecto) { this.tipoDefecto = tipoDefecto; }
    public Integer getCantidad() { return cantidad; }
    public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
}