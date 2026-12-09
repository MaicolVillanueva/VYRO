package com.vyro.app.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "lote_etapa")
public class LoteEtapa {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_lote_etapa")
    private Long idLoteEtapa;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_lote", nullable = false)
    private LoteProduccion lote;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_etapa", nullable = false)
    private EtapaProduccion etapa;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    @Column(name = "fecha_inicio", nullable = false)
    private LocalDateTime fechaInicio = LocalDateTime.now();

    @Column(name = "fecha_fin")
    private LocalDateTime fechaFin;

    @Column(nullable = false, length = 20)
    private String estado = "EN_PROCESO";

    @Column(length = 500)
    private String observacion;

    public Long getIdLoteEtapa() { return idLoteEtapa; }
    public LoteProduccion getLote() { return lote; }
    public void setLote(LoteProduccion lote) { this.lote = lote; }
    public EtapaProduccion getEtapa() { return etapa; }
    public void setEtapa(EtapaProduccion etapa) { this.etapa = etapa; }
    public Usuario getUsuario() { return usuario; }
    public void setUsuario(Usuario usuario) { this.usuario = usuario; }
    public LocalDateTime getFechaInicio() { return fechaInicio; }
    public void setFechaInicio(LocalDateTime fechaInicio) { this.fechaInicio = fechaInicio; }
    public LocalDateTime getFechaFin() { return fechaFin; }
    public void setFechaFin(LocalDateTime fechaFin) { this.fechaFin = fechaFin; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
}