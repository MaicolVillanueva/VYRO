package com.vyro.app.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "consumo_material_lote")
public class ConsumoMaterialLote {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_consumo")
    private Long idConsumo;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_lote", nullable = false)
    private LoteProduccion lote;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_material", nullable = false)
    private Material material;

    @Column(name = "cantidad_planificada", nullable = false, precision = 18, scale = 4)
    private BigDecimal cantidadPlanificada;

    @Column(name = "cantidad_real", nullable = false, precision = 18, scale = 4)
    private BigDecimal cantidadReal;

    @Column(name = "fecha_registro", nullable = false)
    private LocalDateTime fechaRegistro = LocalDateTime.now();

    @Column(length = 300)
    private String observacion;

    public Long getIdConsumo() { return idConsumo; }
    public LoteProduccion getLote() { return lote; }
    public void setLote(LoteProduccion lote) { this.lote = lote; }
    public Material getMaterial() { return material; }
    public void setMaterial(Material material) { this.material = material; }
    public BigDecimal getCantidadPlanificada() { return cantidadPlanificada; }
    public void setCantidadPlanificada(BigDecimal cantidadPlanificada) { this.cantidadPlanificada = cantidadPlanificada; }
    public BigDecimal getCantidadReal() { return cantidadReal; }
    public void setCantidadReal(BigDecimal cantidadReal) { this.cantidadReal = cantidadReal; }
    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
}