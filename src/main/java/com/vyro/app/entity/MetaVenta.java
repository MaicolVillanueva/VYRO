package com.vyro.app.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "meta_venta",
    uniqueConstraints = @UniqueConstraint(columnNames = {"anio", "mes"})
)
public class MetaVenta {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_meta")
    private Integer idMeta;

    @Column(nullable = false)
    private Integer anio;

    @Column(nullable = false)
    private Integer mes;

    @Column(name = "meta_pares", nullable = false)
    private Integer metaPares = 0;

    @Column(name = "meta_ingresos", nullable = false, precision = 18, scale = 2)
    private BigDecimal metaIngresos = BigDecimal.ZERO;

    @Column(name = "crecimiento_esperado_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal crecimientoEsperadoPct = BigDecimal.ZERO;

    @Column(name = "dias_operativos_semana", nullable = false)
    private Integer diasOperativosSemana = 6;

    @Column(length = 300)
    private String observacion;

    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion = LocalDateTime.now();

    public String getNombreMes() {
        String[] meses = {"", "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
                "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"};
        return (mes != null && mes >= 1 && mes <= 12) ? meses[mes] : String.valueOf(mes);
    }

    public Integer getIdMeta() { return idMeta; }
    public Integer getAnio() { return anio; }
    public void setAnio(Integer anio) { this.anio = anio; }
    public Integer getMes() { return mes; }
    public void setMes(Integer mes) { this.mes = mes; }
    public Integer getMetaPares() { return metaPares; }
    public void setMetaPares(Integer metaPares) { this.metaPares = metaPares; }
    public BigDecimal getMetaIngresos() { return metaIngresos; }
    public void setMetaIngresos(BigDecimal metaIngresos) { this.metaIngresos = metaIngresos; }
    public BigDecimal getCrecimientoEsperadoPct() { return crecimientoEsperadoPct; }
    public void setCrecimientoEsperadoPct(BigDecimal crecimientoEsperadoPct) { this.crecimientoEsperadoPct = crecimientoEsperadoPct; }
    public Integer getDiasOperativosSemana() { return diasOperativosSemana; }
    public void setDiasOperativosSemana(Integer diasOperativosSemana) { this.diasOperativosSemana = diasOperativosSemana; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
    public LocalDateTime getFechaCreacion() { return fechaCreacion; }
}