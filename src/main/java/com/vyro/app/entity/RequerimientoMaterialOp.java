package com.vyro.app.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "requerimiento_material_op")
public class RequerimientoMaterialOp {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_requerimiento")
    private Long idRequerimiento;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_detalle_op", nullable = false)
    private DetalleOrdenProduccion detalleOp;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_material", nullable = false)
    private Material material;

    @Column(name = "cantidad_requerida", nullable = false, precision = 18, scale = 8)
    private BigDecimal cantidadRequerida;

    @Column(name = "cantidad_disponible", nullable = false, precision = 18, scale = 8)
    private BigDecimal cantidadDisponible = BigDecimal.ZERO;

    @Column(name = "cantidad_faltante", nullable = false, precision = 18, scale = 8)
    private BigDecimal cantidadFaltante = BigDecimal.ZERO;

    @Column(name = "fecha_calculo", nullable = false)
    private LocalDateTime fechaCalculo = LocalDateTime.now();

    public boolean isSuficiente() {
        return cantidadFaltante.compareTo(BigDecimal.ZERO) == 0;
    }

    public Long getIdRequerimiento() { return idRequerimiento; }
    public DetalleOrdenProduccion getDetalleOp() { return detalleOp; }
    public void setDetalleOp(DetalleOrdenProduccion detalleOp) { this.detalleOp = detalleOp; }
    public Material getMaterial() { return material; }
    public void setMaterial(Material material) { this.material = material; }
    public BigDecimal getCantidadRequerida() { return cantidadRequerida; }
    public void setCantidadRequerida(BigDecimal cantidadRequerida) { this.cantidadRequerida = cantidadRequerida; }
    public BigDecimal getCantidadDisponible() { return cantidadDisponible; }
    public void setCantidadDisponible(BigDecimal cantidadDisponible) { this.cantidadDisponible = cantidadDisponible; }
    public BigDecimal getCantidadFaltante() { return cantidadFaltante; }
    public void setCantidadFaltante(BigDecimal cantidadFaltante) { this.cantidadFaltante = cantidadFaltante; }
    public LocalDateTime getFechaCalculo() { return fechaCalculo; }
    public void setFechaCalculo(LocalDateTime fechaCalculo) { this.fechaCalculo = fechaCalculo; }
}