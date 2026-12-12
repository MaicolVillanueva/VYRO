package com.vyro.app.entity;

import com.vyro.app.util.CalculoPagoTrabajo;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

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

    @ManyToOne
    @JoinColumn(name = "id_modelo")
    private Modelo modelo;

    @Column(name = "modelo_codigo", length = 30)
    private String modeloCodigo;

    @Column(name = "modelo_nombre", length = 100)
    private String modeloNombre;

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

    /** Cantidad exacta en la unidad de la tarifa (par o docena). */
    @Column(nullable = false, precision = 18, scale = 8)
    private BigDecimal cantidad;

    @Column(name = "cantidad_base", nullable = false, precision = 18, scale = 8)
    private BigDecimal cantidadBase = BigDecimal.ZERO;

    @Column(name = "unidad_calculo", nullable = false, length = 30)
    private String unidadCalculo;

    @Column(name = "monto_generado", nullable = false, precision = 18, scale = 2)
    private BigDecimal montoGenerado = BigDecimal.ZERO;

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

    /** Snapshots históricos: no cambian si después se modifica la tarifa. */
    @Column(name = "tarifa_monto", nullable = false, precision = 18, scale = 2)
    private BigDecimal tarifaMonto = BigDecimal.ZERO;

    @Column(name = "tarifa_modalidad", length = 50)
    private String tarifaModalidad;

    @Column(name = "base_calculo", nullable = false, length = 10)
    private String baseCalculo = CalculoPagoTrabajo.BASE_PAR;

    @Column(name = "tipo_cantidad_pago", nullable = false, length = 20)
    private String tipoCantidadPago = CalculoPagoTrabajo.TIPO_TRABAJADOS;

    @Column(name = "regla_fraccion", nullable = false, length = 30)
    private String reglaFraccion = CalculoPagoTrabajo.REGLA_FRACCION_EXACTA;

    /**
     * Clave idempotente para avances acumulados por lote. Evita crear dos
     * registros y pagar dos veces el mismo avance.
     */
    @Column(name = "clave_origen", length = 160)
    private String claveOrigen;

    @Column(length = 300)
    private String observacion;

    @OneToMany(mappedBy = "registroTrabajo", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("fecha ASC, idAvance ASC")
    private List<AvanceTrabajo> avances = new ArrayList<>();

    public void agregarAvance(AvanceTrabajo avance) {
        avance.setRegistroTrabajo(this);
        this.avances.add(avance);
    }

    public boolean isLiquidado() {
        return liquidacion != null;
    }

    public String getDescripcionModelo() {
        if (modeloCodigo != null && modeloNombre != null) {
            return modeloCodigo + " · " + modeloNombre;
        }
        if (modelo != null) {
            return modelo.getCodigo() + " · " + modelo.getNombre();
        }
        return "Sin modelo específico";
    }

    public BigDecimal getMontoPendienteLiquidar() {
        return isLiquidado() ? BigDecimal.ZERO : montoGenerado;
    }

    public Long getIdRegistroTrabajo() { return idRegistroTrabajo; }
    public Trabajador getTrabajador() { return trabajador; }
    public void setTrabajador(Trabajador trabajador) { this.trabajador = trabajador; }
    public Modelo getModelo() { return modelo; }
    public void setModelo(Modelo modelo) { this.modelo = modelo; }
    public String getModeloCodigo() { return modeloCodigo; }
    public void setModeloCodigo(String modeloCodigo) { this.modeloCodigo = modeloCodigo; }
    public String getModeloNombre() { return modeloNombre; }
    public void setModeloNombre(String modeloNombre) { this.modeloNombre = modeloNombre; }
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
    public BigDecimal getCantidadBase() { return cantidadBase; }
    public void setCantidadBase(BigDecimal cantidadBase) { this.cantidadBase = cantidadBase; }
    public String getUnidadCalculo() { return unidadCalculo; }
    public void setUnidadCalculo(String unidadCalculo) { this.unidadCalculo = unidadCalculo; }
    public BigDecimal getMontoGenerado() { return montoGenerado; }
    public void setMontoGenerado(BigDecimal montoGenerado) { this.montoGenerado = montoGenerado; }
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
    public BigDecimal getTarifaMonto() { return tarifaMonto; }
    public void setTarifaMonto(BigDecimal tarifaMonto) { this.tarifaMonto = tarifaMonto; }
    public String getTarifaModalidad() { return tarifaModalidad; }
    public void setTarifaModalidad(String tarifaModalidad) { this.tarifaModalidad = tarifaModalidad; }
    public String getBaseCalculo() { return baseCalculo; }
    public void setBaseCalculo(String baseCalculo) { this.baseCalculo = baseCalculo; }
    public String getTipoCantidadPago() { return tipoCantidadPago; }
    public void setTipoCantidadPago(String tipoCantidadPago) { this.tipoCantidadPago = tipoCantidadPago; }
    public String getReglaFraccion() { return reglaFraccion; }
    public void setReglaFraccion(String reglaFraccion) { this.reglaFraccion = reglaFraccion; }
    public String getClaveOrigen() { return claveOrigen; }
    public void setClaveOrigen(String claveOrigen) { this.claveOrigen = claveOrigen; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
    public List<AvanceTrabajo> getAvances() { return avances; }
}
