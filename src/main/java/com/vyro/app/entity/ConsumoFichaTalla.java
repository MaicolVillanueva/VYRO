package com.vyro.app.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "consumo_ficha_talla",
    uniqueConstraints = @UniqueConstraint(columnNames = {"id_detalle_ficha", "id_talla"})
)
public class ConsumoFichaTalla {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_consumo_ficha_talla")
    private Integer idConsumoFichaTalla;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_detalle_ficha", nullable = false)
    private DetalleFichaTecnica detalleFicha;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_talla", nullable = false)
    private Talla talla;

    @Column(name = "consumo_por_par", nullable = false, precision = 18, scale = 8)
    private BigDecimal consumoPorPar;

    public Integer getIdConsumoFichaTalla() { return idConsumoFichaTalla; }
    public DetalleFichaTecnica getDetalleFicha() { return detalleFicha; }
    public void setDetalleFicha(DetalleFichaTecnica detalleFicha) { this.detalleFicha = detalleFicha; }
    public Talla getTalla() { return talla; }
    public void setTalla(Talla talla) { this.talla = talla; }
    public BigDecimal getConsumoPorPar() { return consumoPorPar; }
    public void setConsumoPorPar(BigDecimal consumoPorPar) { this.consumoPorPar = consumoPorPar; }
}
