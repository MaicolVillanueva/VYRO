package com.vyro.app.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Delta de producción registrado sobre un trabajo acumulado. Guardar el delta
 * permite auditar cuánto se pagó en cada avance sin duplicar el importe total
 * del registro padre.
 */
@Entity
@Table(name = "registro_trabajo_avance")
public class AvanceTrabajo {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_avance")
    private Long idAvance;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_registro_trabajo", nullable = false)
    private RegistroTrabajo registroTrabajo;

    @Column(nullable = false)
    private LocalDateTime fecha = LocalDateTime.now();

    @Column(name = "pares_trabajados", nullable = false)
    private Integer paresTrabajados = 0;

    @Column(name = "pares_terminados", nullable = false)
    private Integer paresTerminados = 0;

    @Column(name = "pares_aprobados", nullable = false)
    private Integer paresAprobados = 0;

    @Column(name = "pares_rechazados", nullable = false)
    private Integer paresRechazados = 0;

    @Column(name = "pares_reparables", nullable = false)
    private Integer paresReparables = 0;

    @Column(name = "cantidad_pago", nullable = false, precision = 18, scale = 8)
    private BigDecimal cantidadPago = BigDecimal.ZERO;

    @Column(name = "monto_delta", nullable = false, precision = 18, scale = 2)
    private BigDecimal montoDelta = BigDecimal.ZERO;

    /** Snapshot de la tarifa utilizada en este avance, aunque luego cambie. */
    @ManyToOne
    @JoinColumn(name = "id_tarifa")
    private TarifaTrabajador tarifa;

    @Column(name = "tarifa_monto", nullable = false, precision = 18, scale = 2)
    private BigDecimal tarifaMonto = BigDecimal.ZERO;

    @Column(name = "base_calculo", nullable = false, length = 10)
    private String baseCalculo = "PAR";

    @Column(name = "tipo_cantidad_pago", nullable = false, length = 20)
    private String tipoCantidadPago = "TRABAJADOS";

    @Column(name = "regla_fraccion", nullable = false, length = 30)
    private String reglaFraccion = "FRACCION_EXACTA";

    @Column(length = 300)
    private String observacion;

    public Long getIdAvance() { return idAvance; }
    public RegistroTrabajo getRegistroTrabajo() { return registroTrabajo; }
    public void setRegistroTrabajo(RegistroTrabajo registroTrabajo) { this.registroTrabajo = registroTrabajo; }
    public LocalDateTime getFecha() { return fecha; }
    public void setFecha(LocalDateTime fecha) { this.fecha = fecha; }
    public Integer getParesTrabajados() { return paresTrabajados; }
    public void setParesTrabajados(Integer paresTrabajados) { this.paresTrabajados = paresTrabajados; }
    public Integer getParesTerminados() { return paresTerminados; }
    public void setParesTerminados(Integer paresTerminados) { this.paresTerminados = paresTerminados; }
    public Integer getParesAprobados() { return paresAprobados; }
    public void setParesAprobados(Integer paresAprobados) { this.paresAprobados = paresAprobados; }
    public Integer getParesRechazados() { return paresRechazados; }
    public void setParesRechazados(Integer paresRechazados) { this.paresRechazados = paresRechazados; }
    public Integer getParesReparables() { return paresReparables; }
    public void setParesReparables(Integer paresReparables) { this.paresReparables = paresReparables; }
    public BigDecimal getCantidadPago() { return cantidadPago; }
    public void setCantidadPago(BigDecimal cantidadPago) { this.cantidadPago = cantidadPago; }
    public BigDecimal getMontoDelta() { return montoDelta; }
    public void setMontoDelta(BigDecimal montoDelta) { this.montoDelta = montoDelta; }
    public TarifaTrabajador getTarifa() { return tarifa; }
    public void setTarifa(TarifaTrabajador tarifa) { this.tarifa = tarifa; }
    public BigDecimal getTarifaMonto() { return tarifaMonto; }
    public void setTarifaMonto(BigDecimal tarifaMonto) { this.tarifaMonto = tarifaMonto; }
    public String getBaseCalculo() { return baseCalculo; }
    public void setBaseCalculo(String baseCalculo) { this.baseCalculo = baseCalculo; }
    public String getTipoCantidadPago() { return tipoCantidadPago; }
    public void setTipoCantidadPago(String tipoCantidadPago) { this.tipoCantidadPago = tipoCantidadPago; }
    public String getReglaFraccion() { return reglaFraccion; }
    public void setReglaFraccion(String reglaFraccion) { this.reglaFraccion = reglaFraccion; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
}
