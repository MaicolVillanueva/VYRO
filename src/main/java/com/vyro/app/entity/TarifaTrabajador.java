package com.vyro.app.entity;

import com.vyro.app.util.CalculoPagoTrabajo;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "tarifa_trabajador")
public class TarifaTrabajador {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_tarifa")
    private Integer idTarifa;

    /** Puede ser nulo cuando la tarifa es general para un modelo. */
    @ManyToOne
    @JoinColumn(name = "id_trabajador")
    private Trabajador trabajador;

    /** Puede ser nulo cuando la tarifa aplica a cualquier modelo. */
    @ManyToOne
    @JoinColumn(name = "id_modelo")
    private Modelo modelo;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_modalidad", nullable = false)
    private ModalidadPago modalidad;

    @ManyToOne
    @JoinColumn(name = "id_etapa")
    private EtapaProduccion etapa;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal monto;

    @Column(name = "fecha_inicio", nullable = false)
    private LocalDate fechaInicio = LocalDate.now();

    @Column(name = "fecha_fin")
    private LocalDate fechaFin;

    @Column(nullable = false)
    private Boolean estado = true;

    /** PAR o DOCENA: unidad en la que se expresa el monto. */
    @Column(name = "base_calculo", nullable = false, length = 10)
    private String baseCalculo = CalculoPagoTrabajo.BASE_PAR;

    /** TRABAJADOS, TERMINADOS o APROBADOS. */
    @Column(name = "tipo_cantidad_pago", nullable = false, length = 20)
    private String tipoCantidadPago = CalculoPagoTrabajo.TIPO_TRABAJADOS;

    /** Regla aplicada a fracciones de docena. */
    @Column(name = "regla_fraccion", nullable = false, length = 30)
    private String reglaFraccion = CalculoPagoTrabajo.REGLA_FRACCION_EXACTA;

    /** Es informativa; no cambia el cálculo de una liquidación ya generada. */
    @Column(name = "frecuencia_pago", nullable = false, length = 20)
    private String frecuenciaPago = "SEGUN_LIQUIDACION";

    @PrePersist
    @PreUpdate
    private void normalizar() {
        if (baseCalculo == null) baseCalculo = CalculoPagoTrabajo.BASE_PAR;
        if (tipoCantidadPago == null) tipoCantidadPago = CalculoPagoTrabajo.TIPO_TRABAJADOS;
        if (reglaFraccion == null) reglaFraccion = CalculoPagoTrabajo.REGLA_FRACCION_EXACTA;
        if (frecuenciaPago == null) frecuenciaPago = "SEGUN_LIQUIDACION";
        if (fechaInicio == null) fechaInicio = LocalDate.now();
        if (estado == null) estado = true;
        if (monto == null) monto = BigDecimal.ZERO;
        baseCalculo = CalculoPagoTrabajo.normalizarBase(baseCalculo);
        tipoCantidadPago = CalculoPagoTrabajo.normalizarTipoCantidad(tipoCantidadPago);
        reglaFraccion = CalculoPagoTrabajo.normalizarRegla(reglaFraccion);
    }

    public boolean aplicaA(Integer idTrabajador, Integer idModelo, LocalDate fecha) {
        if (!Boolean.TRUE.equals(estado)) {
            return false;
        }
        if (fecha != null) {
            if (fechaInicio != null && fecha.isBefore(fechaInicio)) return false;
            if (fechaFin != null && fecha.isAfter(fechaFin)) return false;
        }
        if (trabajador != null && !trabajador.getIdTrabajador().equals(idTrabajador)) {
            return false;
        }
        if (modelo != null && !modelo.getIdModelo().equals(idModelo)) {
            return false;
        }
        return true;
    }

    /**
     * Prioriza una tarifa por trabajador y modelo sobre una general. A mayor
     * especificidad, mayor prioridad.
     */
    public int getPrioridadAplicacion() {
        int prioridad = 0;
        if (trabajador != null) prioridad += 2;
        if (modelo != null) prioridad += 1;
        return prioridad;
    }

    public BigDecimal getMontoPorPar() {
        return CalculoPagoTrabajo.montoPorPar(monto, baseCalculo);
    }

    public BigDecimal getMontoPorDocena() {
        return CalculoPagoTrabajo.montoPorDocena(monto, baseCalculo);
    }

    public String getAmbito() {
        if (trabajador != null && modelo != null) {
            return trabajador.getNombreCompleto() + " · " + modelo.getNombre();
        }
        if (trabajador != null) {
            return trabajador.getNombreCompleto();
        }
        if (modelo != null) {
            return "General · " + modelo.getNombre();
        }
        return "General";
    }

    public String getDescripcionCorta() {
        String mod = modalidad != null ? modalidad.getNombre().replace("_", " ") : "TARIFA";
        String et = (etapa != null) ? " (" + etapa.getNombre() + ")" : "";
        String base = CalculoPagoTrabajo.BASE_DOCENA.equals(CalculoPagoTrabajo.normalizarBase(baseCalculo))
                ? " / docena" : " / par";
        return getAmbito() + " · " + mod + et + " — S/ " + String.format("%.2f", monto) + base;
    }

    public String getEtiquetaBase() {
        return CalculoPagoTrabajo.BASE_DOCENA.equals(CalculoPagoTrabajo.normalizarBase(baseCalculo))
                ? "por docena" : "por par";
    }

    public String getEtiquetaTipoCantidad() {
        return switch (CalculoPagoTrabajo.normalizarTipoCantidad(tipoCantidadPago)) {
            case CalculoPagoTrabajo.TIPO_APROBADOS -> "pares aprobados";
            case CalculoPagoTrabajo.TIPO_TERMINADOS -> "pares terminados";
            default -> "pares trabajados";
        };
    }

    public String getEtiquetaReglaFraccion() {
        return switch (CalculoPagoTrabajo.normalizarRegla(reglaFraccion)) {
            case CalculoPagoTrabajo.REGLA_SOLO_DOCENA_COMPLETA -> "solo docenas completas";
            case CalculoPagoTrabajo.REGLA_SOLO_PAR_COMPLETO -> "solo pares completos";
            case CalculoPagoTrabajo.REGLA_REDONDEAR_ARRIBA -> "redondear hacia arriba";
            default -> "fracción exacta";
        };
    }

    public Integer getIdTarifa() { return idTarifa; }
    public Trabajador getTrabajador() { return trabajador; }
    public void setTrabajador(Trabajador trabajador) { this.trabajador = trabajador; }
    public Modelo getModelo() { return modelo; }
    public void setModelo(Modelo modelo) { this.modelo = modelo; }
    public ModalidadPago getModalidad() { return modalidad; }
    public void setModalidad(ModalidadPago modalidad) { this.modalidad = modalidad; }
    public EtapaProduccion getEtapa() { return etapa; }
    public void setEtapa(EtapaProduccion etapa) { this.etapa = etapa; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
    public LocalDate getFechaInicio() { return fechaInicio; }
    public void setFechaInicio(LocalDate fechaInicio) { this.fechaInicio = fechaInicio; }
    public LocalDate getFechaFin() { return fechaFin; }
    public void setFechaFin(LocalDate fechaFin) { this.fechaFin = fechaFin; }
    public Boolean getEstado() { return estado; }
    public void setEstado(Boolean estado) { this.estado = estado; }
    public String getBaseCalculo() { return baseCalculo; }
    public void setBaseCalculo(String baseCalculo) { this.baseCalculo = baseCalculo; }
    public String getTipoCantidadPago() { return tipoCantidadPago; }
    public void setTipoCantidadPago(String tipoCantidadPago) { this.tipoCantidadPago = tipoCantidadPago; }
    public String getReglaFraccion() { return reglaFraccion; }
    public void setReglaFraccion(String reglaFraccion) { this.reglaFraccion = reglaFraccion; }
    public String getFrecuenciaPago() { return frecuenciaPago; }
    public void setFrecuenciaPago(String frecuenciaPago) { this.frecuenciaPago = frecuenciaPago; }
}
