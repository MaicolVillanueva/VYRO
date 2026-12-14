package com.vyro.app.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.BatchSize;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "control_calidad")
public class ControlCalidad {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_control")
    private Integer idControl;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_lote", nullable = false)
    private LoteProduccion lote;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    @Column(nullable = false)
    private LocalDateTime fecha = LocalDateTime.now();

    @Column(name = "cantidad_revisada", nullable = false)
    private Integer cantidadRevisada;

    @Column(name = "cantidad_aprobada", nullable = false)
    private Integer cantidadAprobada = 0;

    @Column(name = "cantidad_reparable", nullable = false)
    private Integer cantidadReparable = 0;

    @Column(name = "cantidad_defectuosa", nullable = false)
    private Integer cantidadDefectuosa = 0;

    @Column(length = 500)
    private String observacion;

    @OneToMany(mappedBy = "control", cascade = CascadeType.ALL)
    @BatchSize(size = 50)
    private List<DetalleDefecto> defectos = new ArrayList<>();

    public BigDecimal getPorcentajeDefectos() {
        if (cantidadRevisada == null || cantidadRevisada == 0) {
            return BigDecimal.ZERO;
        }
        int noAprobados = (cantidadReparable != null ? cantidadReparable : 0)
                + (cantidadDefectuosa != null ? cantidadDefectuosa : 0);
        return BigDecimal.valueOf(noAprobados * 100.0)
                .divide(BigDecimal.valueOf(cantidadRevisada), 1, RoundingMode.HALF_UP);
    }

    public Integer getIdControl() { return idControl; }
    public LoteProduccion getLote() { return lote; }
    public void setLote(LoteProduccion lote) { this.lote = lote; }
    public Usuario getUsuario() { return usuario; }
    public void setUsuario(Usuario usuario) { this.usuario = usuario; }
    public LocalDateTime getFecha() { return fecha; }
    public Integer getCantidadRevisada() { return cantidadRevisada; }
    public void setCantidadRevisada(Integer cantidadRevisada) { this.cantidadRevisada = cantidadRevisada; }
    public Integer getCantidadAprobada() { return cantidadAprobada; }
    public void setCantidadAprobada(Integer cantidadAprobada) { this.cantidadAprobada = cantidadAprobada; }
    public Integer getCantidadReparable() { return cantidadReparable; }
    public void setCantidadReparable(Integer cantidadReparable) { this.cantidadReparable = cantidadReparable; }
    public Integer getCantidadDefectuosa() { return cantidadDefectuosa; }
    public void setCantidadDefectuosa(Integer cantidadDefectuosa) { this.cantidadDefectuosa = cantidadDefectuosa; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
    public List<DetalleDefecto> getDefectos() { return defectos; }
}