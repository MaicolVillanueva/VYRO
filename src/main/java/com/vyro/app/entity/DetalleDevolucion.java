package com.vyro.app.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "detalle_devolucion")
public class DetalleDevolucion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle_devolucion")
    private Integer idDetalleDevolucion;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_devolucion", nullable = false)
    private DevolucionCliente devolucion;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_variante", nullable = false)
    private ProductoVariante variante;

    @ManyToOne
    @JoinColumn(name = "id_variante_cambio")
    private ProductoVariante varianteCambio;

    @Column(nullable = false)
    private Integer cantidad;

    @Column(name = "precio_unitario", nullable = false, precision = 18, scale = 2)
    private BigDecimal precioUnitario = BigDecimal.ZERO;

    @Column(name = "condicion_producto", nullable = false, length = 30)
    private String condicionProducto = "BUEN_ESTADO";

    @Column(name = "reingreso_stock", nullable = false)
    private Boolean reingresoStock = true;

    @Column(length = 300)
    private String observacion;

    public Integer getIdDetalleDevolucion() { return idDetalleDevolucion; }
    public DevolucionCliente getDevolucion() { return devolucion; }
    public void setDevolucion(DevolucionCliente devolucion) { this.devolucion = devolucion; }
    public ProductoVariante getVariante() { return variante; }
    public void setVariante(ProductoVariante variante) { this.variante = variante; }
    public ProductoVariante getVarianteCambio() { return varianteCambio; }
    public void setVarianteCambio(ProductoVariante varianteCambio) { this.varianteCambio = varianteCambio; }
    public Integer getCantidad() { return cantidad; }
    public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }
    public BigDecimal getPrecioUnitario() { return precioUnitario; }
    public void setPrecioUnitario(BigDecimal precioUnitario) { this.precioUnitario = precioUnitario; }
    public String getCondicionProducto() { return condicionProducto; }
    public void setCondicionProducto(String condicionProducto) { this.condicionProducto = condicionProducto; }
    public Boolean getReingresoStock() { return reingresoStock; }
    public void setReingresoStock(Boolean reingresoStock) { this.reingresoStock = reingresoStock; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
}