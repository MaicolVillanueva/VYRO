package com.vyro.app.entity;

import com.vyro.app.util.CalculadoraConsumo;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "ficha_tecnica")
public class FichaTecnica {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_ficha")
    private Integer idFicha;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_modelo", nullable = false)
    private Modelo modelo;

    @Column(nullable = false)
    private Integer version = 1;

    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion = LocalDateTime.now();

    @Column(nullable = false)
    private Boolean estado = true;

    @Column(length = 500)
    private String observacion;

    @Column(name = "costo_mano_obra_por_par", nullable = false, precision = 18, scale = 8)
    private BigDecimal costoManoObraPorPar = BigDecimal.ZERO;

    @Column(name = "otros_gastos_por_par", nullable = false, precision = 18, scale = 8)
    private BigDecimal otrosGastosPorPar = BigDecimal.ZERO;

    @OneToMany(mappedBy = "ficha", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<DetalleFichaTecnica> detalles = new ArrayList<>();

    /** Costo real calculado desde registros de trabajadores; no se persiste. */
    @Transient
    private BigDecimal costoManoObraRealPorPar;
    @Transient
    private boolean costoManoObraRealDisponible;

    public BigDecimal getCostoMaterialesPorPar() {
        return getCostoMaterialesPorPar(null);
    }

    public BigDecimal getCostoMaterialesPorPar(Talla talla) {
        return detalles.stream()
                .map(d -> d.getCostoPorPar(talla))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
    }

    public BigDecimal getCostoMaterialesPorDocena() {
        return detalles.stream()
                .map(DetalleFichaTecnica::getCostoPorDocena)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
    }

    public BigDecimal getCostoManoObraPorDocena() {
        return valor(costoManoObraPorPar).multiply(CalculadoraConsumo.PARES_POR_DOCENA)
                .setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
    }

    public BigDecimal getCostoManoObraEfectivoPorPar() {
        return costoManoObraRealDisponible && costoManoObraRealPorPar != null
                ? costoManoObraRealPorPar : getCostoManoObraPorPar();
    }

    public BigDecimal getCostoManoObraEfectivoPorDocena() {
        return getCostoManoObraEfectivoPorPar().multiply(CalculadoraConsumo.PARES_POR_DOCENA)
                .setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
    }

    public BigDecimal getCostoFabricacionEfectivoPorPar() {
        return getCostoMaterialesPorPar()
                .add(getCostoManoObraEfectivoPorPar())
                .add(valor(otrosGastosPorPar))
                .setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
    }

    public BigDecimal getCostoFabricacionEfectivoPorDocena() {
        return getCostoMaterialesPorDocena()
                .add(getCostoManoObraEfectivoPorDocena())
                .add(getOtrosGastosPorDocena())
                .setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
    }

    public void aplicarCostoManoObraReal(BigDecimal costoPorPar) {
        if (costoPorPar != null && costoPorPar.compareTo(BigDecimal.ZERO) > 0) {
            this.costoManoObraRealPorPar = costoPorPar.setScale(
                    CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
            this.costoManoObraRealDisponible = true;
        } else {
            this.costoManoObraRealPorPar = null;
            this.costoManoObraRealDisponible = false;
        }
    }

    public boolean isCostoManoObraRealDisponible() {
        return costoManoObraRealDisponible;
    }

    public BigDecimal getOtrosGastosPorDocena() {
        return valor(otrosGastosPorPar).multiply(CalculadoraConsumo.PARES_POR_DOCENA)
                .setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
    }

    public BigDecimal getCostoFabricacionPorPar() {
        return getCostoMaterialesPorPar()
                .add(valor(costoManoObraPorPar))
                .add(valor(otrosGastosPorPar))
                .setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
    }

    public BigDecimal getCostoFabricacionPorDocena() {
        return getCostoMaterialesPorDocena()
                .add(getCostoManoObraPorDocena())
                .add(getOtrosGastosPorDocena())
                .setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
    }

    public BigDecimal getPrecioVentaPorPar() {
        return modelo == null ? BigDecimal.ZERO : modelo.getPrecioVentaPorPar();
    }

    public BigDecimal getPrecioVentaPorDocena() {
        return modelo == null ? BigDecimal.ZERO : modelo.getPrecioVentaPorDocena();
    }

    public BigDecimal getMargenBrutoPorPar() {
        return getPrecioVentaPorPar().subtract(getCostoMaterialesPorPar())
                .setScale(CalculadoraConsumo.ESCALA_MONEDA, RoundingMode.HALF_UP);
    }

    public BigDecimal getMargenBrutoPorDocena() {
        return getMargenBrutoPorPar().multiply(CalculadoraConsumo.PARES_POR_DOCENA)
                .setScale(CalculadoraConsumo.ESCALA_MONEDA, RoundingMode.HALF_UP);
    }

    public BigDecimal getUtilidadNetaPorPar() {
        return getPrecioVentaPorPar().subtract(getCostoFabricacionPorPar())
                .setScale(CalculadoraConsumo.ESCALA_MONEDA, RoundingMode.HALF_UP);
    }

    public BigDecimal getUtilidadNetaEfectivaPorPar() {
        return getPrecioVentaPorPar().subtract(getCostoFabricacionEfectivoPorPar())
                .setScale(CalculadoraConsumo.ESCALA_MONEDA, RoundingMode.HALF_UP);
    }

    public BigDecimal getUtilidadNetaEfectivaPorDocena() {
        return getUtilidadNetaEfectivaPorPar()
                .multiply(CalculadoraConsumo.PARES_POR_DOCENA)
                .setScale(CalculadoraConsumo.ESCALA_MONEDA, RoundingMode.HALF_UP);
    }

    public BigDecimal getMargenBrutoEstimado() {
        return getMargenBrutoPorPar();
    }

    public BigDecimal getUtilidadEstimadaPorPar() {
        return getUtilidadNetaPorPar();
    }

    private BigDecimal valor(BigDecimal numero) {
        return numero == null ? BigDecimal.ZERO : numero;
    }

    public Integer getIdFicha() { return idFicha; }
    public Modelo getModelo() { return modelo; }
    public void setModelo(Modelo modelo) { this.modelo = modelo; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }
    public LocalDateTime getFechaCreacion() { return fechaCreacion; }
    public Boolean getEstado() { return estado; }
    public void setEstado(Boolean estado) { this.estado = estado; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
    public BigDecimal getCostoManoObraPorPar() { return valor(costoManoObraPorPar); }
    public void setCostoManoObraPorPar(BigDecimal costoManoObraPorPar) { this.costoManoObraPorPar = costoManoObraPorPar; }
    public BigDecimal getOtrosGastosPorPar() { return valor(otrosGastosPorPar); }
    public void setOtrosGastosPorPar(BigDecimal otrosGastosPorPar) { this.otrosGastosPorPar = otrosGastosPorPar; }
    public List<DetalleFichaTecnica> getDetalles() { return detalles; }
}
