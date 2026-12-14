package com.vyro.app.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.BatchSize;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "lote_produccion")
@BatchSize(size = 50)
public class LoteProduccion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_lote")
    private Integer idLote;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_detalle_op", nullable = false)
    private DetalleOrdenProduccion detalleOp;

    @Column(nullable = false, unique = true, length = 30)
    private String codigo;

    @Column(name = "cantidad_programada", nullable = false)
    private Integer cantidadProgramada;

    @Column(name = "cantidad_iniciada", nullable = false)
    private Integer cantidadIniciada = 0;

    @Column(name = "cantidad_terminada", nullable = false)
    private Integer cantidadTerminada = 0;

    @Column(name = "fecha_inicio")
    private LocalDateTime fechaInicio;

    @Column(name = "fecha_fin")
    private LocalDateTime fechaFin;

    @Column(nullable = false, length = 30)
    private String estado = "PENDIENTE";

    /** Copia del costo de la ficha al crear el lote: no cambia si luego se edita la ficha. */
    @Column(name = "costo_mano_obra_por_par", nullable = false, precision = 18, scale = 8)
    private BigDecimal costoManoObraPorPar = BigDecimal.ZERO;

    @Column(name = "otros_gastos_por_par", nullable = false, precision = 18, scale = 8)
    private BigDecimal otrosGastosPorPar = BigDecimal.ZERO;

    @OneToMany(mappedBy = "lote")
    @OrderBy("idLoteEtapa ASC")
    @BatchSize(size = 50)
    private List<LoteEtapa> etapas = new ArrayList<>();

    @OneToMany(mappedBy = "lote")
    @OrderBy("idConsumo ASC")
    @BatchSize(size = 50)
    private List<ConsumoMaterialLote> consumos = new ArrayList<>();

    @OneToMany(mappedBy = "lote")
    @OrderBy("fecha DESC")
    @BatchSize(size = 50)
    private List<ControlCalidad> controles = new ArrayList<>();

    public LoteEtapa getEtapaActual() {
        return etapas.stream()
                .filter(e -> "EN_PROCESO".equals(e.getEstado()))
                .reduce((first, second) -> second)
                .orElse(etapas.isEmpty() ? null : etapas.get(etapas.size() - 1));
    }

    public String getNombreEtapaActual() {
        LoteEtapa actual = getEtapaActual();
        return actual != null ? actual.getEtapa().getNombre().replace("_", " ") : "Sin iniciar";
    }

    public int getOrdenEtapaActual() {
        LoteEtapa actual = getEtapaActual();
        return actual != null ? actual.getEtapa().getOrden() : 0;
    }

    public int getPorcentajeAvance() {
        int orden = getOrdenEtapaActual();
        if ("TERMINADO".equals(estado)) return 100;
        return Math.min(Math.round((orden * 100.0f) / 7.0f), 95);
    }

    public boolean isPuedeAvanzarEtapa() {
        return "EN_PRODUCCION".equals(estado) && getOrdenEtapaActual() < 6;
    }

    public boolean isListoParaCalidad() {
        return "CONTROL_CALIDAD".equals(estado);
    }

    public long getConsumosPendientes() {
        return consumos.stream().filter(c -> !c.isConfirmado()).count();
    }

    public long getConsumosMigrados() {
        return consumos.stream()
                .filter(c -> c.isOrigenMigrado() || (c.isConfirmado() && !c.isConfirmadoManual()))
                .count();
    }

    public boolean isConsumoConfirmado() {
        return consumos.isEmpty() || consumos.stream().allMatch(ConsumoMaterialLote::isConfirmado);
    }

    public BigDecimal getCostoMaterialesPlanificado() {
        return consumos.stream()
                .map(c -> valor(c.getCantidadPlanificada()).multiply(valor(c.getCostoUnitario())))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal getCostoMaterialesReal() {
        return consumos.stream()
                .filter(ConsumoMaterialLote::isConfirmado)
                .map(c -> valor(c.getCostoTotal()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Costo realmente incurrido: se paga sobre todos los pares trabajados
     * (iniciados), aunque algunos hayan sido rechazados o esten en reparacion.
     */
    public BigDecimal getCostoManoObraReal() {
        return valor(costoManoObraPorPar).multiply(BigDecimal.valueOf(cantidadIniciada))
                .setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal getOtrosGastosReal() {
        return valor(otrosGastosPorPar).multiply(BigDecimal.valueOf(cantidadIniciada))
                .setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Pago por par aprobado. Se conserva para talleres cuya regla de pago sea
     * pagar solo lo que pasa control de calidad.
     */
    public BigDecimal getCostoManoObraAprobado() {
        return valor(costoManoObraPorPar).multiply(BigDecimal.valueOf(cantidadTerminada))
                .setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal getOtrosGastosAprobado() {
        return valor(otrosGastosPorPar).multiply(BigDecimal.valueOf(cantidadTerminada))
                .setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal getCostoTotalReal() {
        return getCostoMaterialesReal().add(getCostoManoObraReal()).add(getOtrosGastosReal())
                .setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal getCostoTotalAprobado() {
        return getCostoMaterialesReal().add(getCostoManoObraAprobado()).add(getOtrosGastosAprobado())
                .setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal getCostoTotalEstimado() {
        BigDecimal materiales = getCostoMaterialesPlanificado();
        BigDecimal manoObra = valor(costoManoObraPorPar).multiply(BigDecimal.valueOf(cantidadProgramada));
        BigDecimal otros = valor(otrosGastosPorPar).multiply(BigDecimal.valueOf(cantidadProgramada));
        return materiales.add(manoObra).add(otros).setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal getPrecioVentaPorPar() {
        if (detalleOp == null || detalleOp.getVariante() == null) {
            return BigDecimal.ZERO;
        }
        return detalleOp.getVariante().getPrecioEfectivo();
    }

    public BigDecimal getUtilidadEstimada() {
        return getPrecioVentaPorPar().multiply(BigDecimal.valueOf(cantidadProgramada))
                .subtract(getCostoTotalEstimado())
                .setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal valor(BigDecimal numero) {
        return numero == null ? BigDecimal.ZERO : numero;
    }

    public Integer getIdLote() { return idLote; }
    public DetalleOrdenProduccion getDetalleOp() { return detalleOp; }
    public void setDetalleOp(DetalleOrdenProduccion detalleOp) { this.detalleOp = detalleOp; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
    public Integer getCantidadProgramada() { return cantidadProgramada; }
    public void setCantidadProgramada(Integer cantidadProgramada) { this.cantidadProgramada = cantidadProgramada; }
    public Integer getCantidadIniciada() { return cantidadIniciada; }
    public void setCantidadIniciada(Integer cantidadIniciada) { this.cantidadIniciada = cantidadIniciada; }
    public Integer getCantidadTerminada() { return cantidadTerminada; }
    public void setCantidadTerminada(Integer cantidadTerminada) { this.cantidadTerminada = cantidadTerminada; }
    public LocalDateTime getFechaInicio() { return fechaInicio; }
    public void setFechaInicio(LocalDateTime fechaInicio) { this.fechaInicio = fechaInicio; }
    public LocalDateTime getFechaFin() { return fechaFin; }
    public void setFechaFin(LocalDateTime fechaFin) { this.fechaFin = fechaFin; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public BigDecimal getCostoManoObraPorPar() { return valor(costoManoObraPorPar); }
    public void setCostoManoObraPorPar(BigDecimal costoManoObraPorPar) { this.costoManoObraPorPar = costoManoObraPorPar; }
    public BigDecimal getOtrosGastosPorPar() { return valor(otrosGastosPorPar); }
    public void setOtrosGastosPorPar(BigDecimal otrosGastosPorPar) { this.otrosGastosPorPar = otrosGastosPorPar; }
    public List<LoteEtapa> getEtapas() { return etapas; }
    public List<ConsumoMaterialLote> getConsumos() { return consumos; }
    public List<ControlCalidad> getControles() { return controles; }
}
