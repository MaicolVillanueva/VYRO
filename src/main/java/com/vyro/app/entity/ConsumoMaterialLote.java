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

    @Column(name = "cantidad_planificada", nullable = false, precision = 18, scale = 8)
    private BigDecimal cantidadPlanificada;

    /** Material que realmente salio del almacen al iniciar el lote. */
    @Column(name = "cantidad_entregada", nullable = false, precision = 18, scale = 8)
    private BigDecimal cantidadEntregada = BigDecimal.ZERO;

    /** Se completa cuando el responsable confirma el consumo real. */
    @Column(name = "cantidad_real", precision = 18, scale = 8)
    private BigDecimal cantidadReal;

    @Column(name = "cantidad_devuelta", nullable = false, precision = 18, scale = 8)
    private BigDecimal cantidadDevuelta = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 8)
    private BigDecimal merma = BigDecimal.ZERO;

    /** Costo unitario congelado al momento de entregar el material. */
    @Column(name = "costo_unitario", nullable = false, precision = 18, scale = 8)
    private BigDecimal costoUnitario = BigDecimal.ZERO;

    @Column(name = "costo_total", nullable = false, precision = 18, scale = 2)
    private BigDecimal costoTotal = BigDecimal.ZERO;

    @Column(nullable = false, length = 20)
    private String estado = "PLANIFICADO";

    @Column(name = "fecha_registro", nullable = false)
    private LocalDateTime fechaRegistro = LocalDateTime.now();

    @Column(name = "fecha_confirmacion")
    private LocalDateTime fechaConfirmacion;

    @ManyToOne
    @JoinColumn(name = "id_usuario_confirmacion")
    private Usuario usuarioConfirmacion;

    /**
     * true solo si un responsable confirmo el consumo real despues de la
     * migracion. Los consumos historicos reconstruidos quedan en false.
     */
    @Column(name = "confirmado_manual", nullable = false)
    private boolean confirmadoManual = false;

    /** REGISTRADO para consumos nuevos; MIGRADO para datos reconstruidos. */
    @Column(name = "origen_datos", nullable = false, length = 20)
    private String origenDatos = "REGISTRADO";

    @Column(length = 300)
    private String observacion;

    public boolean isConfirmado() {
        return "CONFIRMADO".equals(estado) || fechaConfirmacion != null;
    }

    public boolean isOrigenMigrado() {
        return "MIGRADO".equals(origenDatos);
    }

    public BigDecimal getCantidadPendiente() {
        if (cantidadReal == null) {
            return cantidadEntregada == null ? BigDecimal.ZERO : cantidadEntregada;
        }
        return cantidadReal;
    }

    public Long getIdConsumo() { return idConsumo; }
    public LoteProduccion getLote() { return lote; }
    public void setLote(LoteProduccion lote) { this.lote = lote; }
    public Material getMaterial() { return material; }
    public void setMaterial(Material material) { this.material = material; }
    public BigDecimal getCantidadPlanificada() { return cantidadPlanificada; }
    public void setCantidadPlanificada(BigDecimal cantidadPlanificada) { this.cantidadPlanificada = cantidadPlanificada; }
    public BigDecimal getCantidadEntregada() { return cantidadEntregada; }
    public void setCantidadEntregada(BigDecimal cantidadEntregada) { this.cantidadEntregada = cantidadEntregada; }
    public BigDecimal getCantidadReal() { return cantidadReal; }
    public void setCantidadReal(BigDecimal cantidadReal) { this.cantidadReal = cantidadReal; }
    public BigDecimal getCantidadDevuelta() { return cantidadDevuelta; }
    public void setCantidadDevuelta(BigDecimal cantidadDevuelta) { this.cantidadDevuelta = cantidadDevuelta; }
    public BigDecimal getMerma() { return merma; }
    public void setMerma(BigDecimal merma) { this.merma = merma; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public void setCostoUnitario(BigDecimal costoUnitario) { this.costoUnitario = costoUnitario; }
    public BigDecimal getCostoTotal() { return costoTotal; }
    public void setCostoTotal(BigDecimal costoTotal) { this.costoTotal = costoTotal; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
    public LocalDateTime getFechaConfirmacion() { return fechaConfirmacion; }
    public void setFechaConfirmacion(LocalDateTime fechaConfirmacion) { this.fechaConfirmacion = fechaConfirmacion; }
    public Usuario getUsuarioConfirmacion() { return usuarioConfirmacion; }
    public void setUsuarioConfirmacion(Usuario usuarioConfirmacion) { this.usuarioConfirmacion = usuarioConfirmacion; }
    public boolean isConfirmadoManual() { return confirmadoManual; }
    public void setConfirmadoManual(boolean confirmadoManual) { this.confirmadoManual = confirmadoManual; }
    public String getOrigenDatos() { return origenDatos; }
    public void setOrigenDatos(String origenDatos) { this.origenDatos = origenDatos; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
}
