package com.vyro.app.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "movimiento_material")
public class MovimientoMaterial {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_movimiento")
    private Long idMovimiento;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_material", nullable = false)
    private Material material;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    @Column(name = "tipo_movimiento", nullable = false, length = 30)
    private String tipoMovimiento;

    @Column(nullable = false, precision = 18, scale = 8)
    private BigDecimal cantidad;

    @Column(name = "stock_anterior", nullable = false, precision = 18, scale = 8)
    private BigDecimal stockAnterior;

    @Column(name = "stock_nuevo", nullable = false, precision = 18, scale = 8)
    private BigDecimal stockNuevo;

    @Column(name = "costo_unitario", nullable = false, precision = 18, scale = 8)
    private BigDecimal costoUnitario = BigDecimal.ZERO;

    @Column(name = "costo_total", nullable = false, precision = 18, scale = 2)
    private BigDecimal costoTotal = BigDecimal.ZERO;

    /**
     * true cuando el costo fue reconstruido por una migracion (por ejemplo,
     * con el costo promedio vigente) y no capturado en el momento real.
     */
    @Column(name = "costo_estimado", nullable = false)
    private boolean costoEstimado = false;

    /** REGISTRADO para movimientos nuevos; MIGRADO para datos reconstruidos. */
    @Column(name = "origen_datos", nullable = false, length = 20)
    private String origenDatos = "REGISTRADO";

    @Column(length = 250)
    private String motivo;

    @Column(name = "tipo_referencia", length = 50)
    private String tipoReferencia;

    @Column(name = "id_referencia")
    private Integer idReferencia;

    @Column(nullable = false)
    private LocalDateTime fecha = LocalDateTime.now();

    public Long getIdMovimiento() { return idMovimiento; }
    public Material getMaterial() { return material; }
    public void setMaterial(Material material) { this.material = material; }
    public Usuario getUsuario() { return usuario; }
    public void setUsuario(Usuario usuario) { this.usuario = usuario; }
    public String getTipoMovimiento() { return tipoMovimiento; }
    public void setTipoMovimiento(String tipoMovimiento) { this.tipoMovimiento = tipoMovimiento; }
    public BigDecimal getCantidad() { return cantidad; }
    public void setCantidad(BigDecimal cantidad) { this.cantidad = cantidad; }
    public BigDecimal getStockAnterior() { return stockAnterior; }
    public void setStockAnterior(BigDecimal stockAnterior) { this.stockAnterior = stockAnterior; }
    public BigDecimal getStockNuevo() { return stockNuevo; }
    public void setStockNuevo(BigDecimal stockNuevo) { this.stockNuevo = stockNuevo; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public void setCostoUnitario(BigDecimal costoUnitario) { this.costoUnitario = costoUnitario; }
    public BigDecimal getCostoTotal() { return costoTotal; }
    public void setCostoTotal(BigDecimal costoTotal) { this.costoTotal = costoTotal; }
    public boolean isCostoEstimado() { return costoEstimado; }
    public void setCostoEstimado(boolean costoEstimado) { this.costoEstimado = costoEstimado; }
    public String getOrigenDatos() { return origenDatos; }
    public void setOrigenDatos(String origenDatos) { this.origenDatos = origenDatos; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
    public String getTipoReferencia() { return tipoReferencia; }
    public void setTipoReferencia(String tipoReferencia) { this.tipoReferencia = tipoReferencia; }
    public Integer getIdReferencia() { return idReferencia; }
    public void setIdReferencia(Integer idReferencia) { this.idReferencia = idReferencia; }
    public LocalDateTime getFecha() { return fecha; }
    public boolean isEntrada() {
        return tipoMovimiento != null && tipoMovimiento.startsWith("ENTRADA_");
    }

    public String getTipoLegible() {
        if (tipoMovimiento == null) return "-";
        return switch (tipoMovimiento) {
            case "ENTRADA_COMPRA" -> "Compra de material";
            case "ENTRADA_AJUSTE" -> "Stock inicial / Ajuste (+)";
            case "ENTRADA_DEVOLUCION_PRODUCCION" -> "Devolucion desde produccion";
            case "SALIDA_PRODUCCION" -> "Entregado a produccion";
            case "SALIDA_PRODUCCION_ADICIONAL" -> "Consumo adicional de produccion";
            case "SALIDA_AJUSTE" -> "Merma / Dano (-)";
            default -> tipoMovimiento.replace("_", " ");
        };
    }
}