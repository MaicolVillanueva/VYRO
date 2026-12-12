package com.vyro.app.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "liquidacion_trabajador")
public class LiquidacionTrabajador {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_liquidacion")
    private Integer idLiquidacion;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_trabajador", nullable = false)
    private Trabajador trabajador;

    @Column(name = "fecha_inicio", nullable = false)
    private LocalDate fechaInicio;

    @Column(name = "fecha_fin", nullable = false)
    private LocalDate fechaFin;

    @Column(name = "monto_bruto", nullable = false, precision = 18, scale = 2)
    private BigDecimal montoBruto = BigDecimal.ZERO;

    @Column(name = "monto_adelantos", nullable = false, precision = 18, scale = 2)
    private BigDecimal montoAdelantos = BigDecimal.ZERO;

    @Column(name = "monto_descuentos", nullable = false, precision = 18, scale = 2)
    private BigDecimal montoDescuentos = BigDecimal.ZERO;

    @Column(name = "monto_neto", nullable = false, precision = 18, scale = 2)
    private BigDecimal montoNeto = BigDecimal.ZERO;

    @Column(nullable = false, length = 20)
    private String estado = "PENDIENTE";

    /** SEMANAL, QUINCENAL, MENSUAL o SEGUN_LIQUIDACION. */
    @Column(nullable = false, length = 20)
    private String frecuencia = "SEGUN_LIQUIDACION";

    @Column(name = "fecha_generacion", nullable = false)
    private LocalDateTime fechaGeneracion = LocalDateTime.now();

    @OneToMany(mappedBy = "liquidacion")
    @OrderBy("fecha DESC")
    private List<PagoTrabajador> pagos = new ArrayList<>();

    public BigDecimal getTotalPagado() {
        return pagos.stream()
                .map(PagoTrabajador::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal getSaldoPendiente() {
        BigDecimal saldo = montoNeto.subtract(getTotalPagado());
        return saldo.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : saldo;
    }

    public Integer getIdLiquidacion() { return idLiquidacion; }
    public Trabajador getTrabajador() { return trabajador; }
    public void setTrabajador(Trabajador trabajador) { this.trabajador = trabajador; }
    public LocalDate getFechaInicio() { return fechaInicio; }
    public void setFechaInicio(LocalDate fechaInicio) { this.fechaInicio = fechaInicio; }
    public LocalDate getFechaFin() { return fechaFin; }
    public void setFechaFin(LocalDate fechaFin) { this.fechaFin = fechaFin; }
    public BigDecimal getMontoBruto() { return montoBruto; }
    public void setMontoBruto(BigDecimal montoBruto) { this.montoBruto = montoBruto; }
    public BigDecimal getMontoAdelantos() { return montoAdelantos; }
    public void setMontoAdelantos(BigDecimal montoAdelantos) { this.montoAdelantos = montoAdelantos; }
    public BigDecimal getMontoDescuentos() { return montoDescuentos; }
    public void setMontoDescuentos(BigDecimal montoDescuentos) { this.montoDescuentos = montoDescuentos; }
    public BigDecimal getMontoNeto() { return montoNeto; }
    public void setMontoNeto(BigDecimal montoNeto) { this.montoNeto = montoNeto; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public String getFrecuencia() { return frecuencia; }
    public void setFrecuencia(String frecuencia) { this.frecuencia = frecuencia; }
    public LocalDateTime getFechaGeneracion() { return fechaGeneracion; }
    public List<PagoTrabajador> getPagos() { return pagos; }
}