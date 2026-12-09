package com.vyro.app.entity;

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

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_trabajador", nullable = false)
    private Trabajador trabajador;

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

    public String getDescripcionCorta() {
        String mod = modalidad.getNombre().replace("_", " ");
        String et = (etapa != null) ? " (" + etapa.getNombre() + ")" : "";
        return mod + et + " — S/ " + String.format("%.2f", monto);
    }

    public Integer getIdTarifa() { return idTarifa; }
    public Trabajador getTrabajador() { return trabajador; }
    public void setTrabajador(Trabajador trabajador) { this.trabajador = trabajador; }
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
}