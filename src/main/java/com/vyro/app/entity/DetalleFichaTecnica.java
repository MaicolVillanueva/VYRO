package com.vyro.app.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;

@Entity
@Table(
    name = "detalle_ficha_tecnica",
    uniqueConstraints = @UniqueConstraint(columnNames = {"id_ficha", "id_material"})
)
public class DetalleFichaTecnica {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle_ficha")
    private Integer idDetalleFicha;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_ficha", nullable = false)
    private FichaTecnica ficha;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_material", nullable = false)
    private Material material;

    @Column(name = "cantidad_por_par", nullable = false, precision = 18, scale = 4)
    private BigDecimal cantidadPorPar;

    public BigDecimal getCostoPorPar() {
        if (material == null || material.getCostoPromedio() == null || cantidadPorPar == null) {
            return BigDecimal.ZERO;
        }
        return cantidadPorPar.multiply(material.getCostoPromedio()).setScale(2, RoundingMode.HALF_UP);
    }

    public Integer getIdDetalleFicha() { return idDetalleFicha; }
    public FichaTecnica getFicha() { return ficha; }
    public void setFicha(FichaTecnica ficha) { this.ficha = ficha; }
    public Material getMaterial() { return material; }
    public void setMaterial(Material material) { this.material = material; }
    public BigDecimal getCantidadPorPar() { return cantidadPorPar; }
    public void setCantidadPorPar(BigDecimal cantidadPorPar) { this.cantidadPorPar = cantidadPorPar; }
}