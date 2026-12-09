package com.vyro.app.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "registro_trabajo")
public class RegistroTrabajo {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_registro_trabajo")
    private Long idRegistroTrabajo;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_trabajador", nullable = false)
    private Trabajador trabajador;

    @Column(name = "id_lote")
    private Integer idLote;

    @ManyToOne
    @JoinColumn(name = "id_etapa")
    private EtapaProduccion etapa;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_tarifa", nullable = false)
    private TarifaTrabajador tarifa;

    @ManyToOne
    @JoinColumn(name = "id_liquidacion")
    private LiquidacionTrabajador liquidacion;

    @Column(nullable = false)
    private LocalDateTime fecha = LocalDateTime.now();

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal cantidad;

    @Column(name = "unidad_calculo", nullable = false, length = 30)
    private String unidadCalculo;

    @Column(name = "monto_generado", nullable = false, precision = 18, scale = 2)
    private BigDecimal montoGenerado;

    @Column(length = 300)
    private String observacion;

    public Long getIdRegistroTrabajo() { return idRegistroTrabajo; }
    public Trabajador getTrabajador() { return trabajador; }
    public void setTrabajador(Trabajador trabajador) { this.trabajador = trabajador; }
    public Integer getIdLote() { return idLote; }
    public void setIdLote(Integer idLote) { this.idLote = idLote; }
    public EtapaProduccion getEtapa() { return etapa; }
    public void setEtapa(EtapaProduccion etapa) { this.etapa = etapa; }
    public TarifaTrabajador getTarifa() { return tarifa; }
    public void setTarifa(TarifaTrabajador tarifa) { this.tarifa = tarifa; }
    public LiquidacionTrabajador getLiquidacion() { return liquidacion; }
    public void setLiquidacion(LiquidacionTrabajador liquidacion) { this.liquidacion = liquidacion; }
    public LocalDateTime getFecha() { return fecha; }
    public void setFecha(LocalDateTime fecha) { this.fecha = fecha; }
    public BigDecimal getCantidad() { return cantidad; }
    public void setCantidad(BigDecimal cantidad) { this.cantidad = cantidad; }
    public String getUnidadCalculo() { return unidadCalculo; }
    public void setUnidadCalculo(String unidadCalculo) { this.unidadCalculo = unidadCalculo; }
    public BigDecimal getMontoGenerado() { return montoGenerado; }
    public void setMontoGenerado(BigDecimal montoGenerado) { this.montoGenerado = montoGenerado; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
}