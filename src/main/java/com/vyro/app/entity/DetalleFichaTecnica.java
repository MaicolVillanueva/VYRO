package com.vyro.app.entity;

import com.vyro.app.util.CalculadoraConsumo;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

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

    /** Cantidad tal como la ingreso el usuario (por par o por docena). */
    @Column(name = "cantidad_original", nullable = false, precision = 18, scale = 8)
    private BigDecimal cantidadOriginal;

    /** PAR o DOCENA. */
    @Column(name = "base_consumo", nullable = false, length = 10)
    private String baseConsumo = CalculadoraConsumo.BASE_PAR;

    /** Cantidad normalizada por par. */
    @Column(name = "consumo_por_par", nullable = false, precision = 18, scale = 8)
    private BigDecimal consumoPorPar;

    @OneToMany(mappedBy = "detalleFicha", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ConsumoFichaTalla> consumosPorTalla = new ArrayList<>();

    public BigDecimal getConsumoPorPar() {
        return consumoPorPar;
    }

    /** Compatibilidad con codigo/templates anteriores. */
    public BigDecimal getCantidadPorPar() {
        return consumoPorPar;
    }

    public BigDecimal getConsumoPorDocena() {
        return CalculadoraConsumo.porDocena(cantidadOriginal, getBaseConsumo());
    }

    public BigDecimal getConsumoPorPar(Talla talla) {
        return buscarConsumoTalla(talla)
                .map(ConsumoFichaTalla::getConsumoPorPar)
                .orElse(getConsumoPorPar());
    }

    public BigDecimal getConsumoPorDocena(Talla talla) {
        BigDecimal porPar = getConsumoPorPar(talla);
        return porPar.multiply(CalculadoraConsumo.PARES_POR_DOCENA)
                .setScale(CalculadoraConsumo.ESCALA_CANTIDAD, RoundingMode.HALF_UP);
    }

    public BigDecimal getConsumoRequerido(int pares) {
        return CalculadoraConsumo.requerido(cantidadOriginal, getBaseConsumo(), pares);
    }

    public BigDecimal getConsumoRequeridoPorTalla(int pares, Talla talla) {
        return buscarConsumoTalla(talla)
                .map(consumo -> consumo.getConsumoPorPar()
                        .multiply(BigDecimal.valueOf(Math.max(pares, 0)))
                        .setScale(CalculadoraConsumo.ESCALA_CANTIDAD, RoundingMode.HALF_UP))
                .orElseGet(() -> getConsumoRequerido(pares));
    }

    public BigDecimal getCostoPorPar() {
        return getCostoPorPar(null);
    }

    public BigDecimal getCostoPorPar(Talla talla) {
        if (material == null || material.getCostoPromedio() == null) {
            return BigDecimal.ZERO.setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
        }
        if (buscarConsumoTalla(talla).isPresent()) {
            // El consumo por talla ya está expresado por par.
            return getConsumoPorPar(talla).multiply(material.getCostoPromedio())
                    .setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
        }
        // Se multiplica la cantidad original por el costo y recién al final se
        // divide entre 12. Así no se redondea el consumo por par antes del
        // importe final.
        BigDecimal costoTotal = cantidadOriginal.multiply(material.getCostoPromedio());
        if (CalculadoraConsumo.BASE_DOCENA.equals(
                CalculadoraConsumo.normalizarBase(baseConsumo))) {
            return costoTotal.divide(CalculadoraConsumo.PARES_POR_DOCENA,
                    CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
        }
        return costoTotal.setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
    }

    public BigDecimal getCostoPorDocena() {
        if (material == null || material.getCostoPromedio() == null) {
            return BigDecimal.ZERO.setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
        }
        return getConsumoPorDocena().multiply(material.getCostoPromedio())
                .setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
    }

    public BigDecimal getCostoPorDocena(Talla talla) {
        if (material == null || material.getCostoPromedio() == null) {
            return BigDecimal.ZERO.setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
        }
        if (buscarConsumoTalla(talla).isPresent()) {
            return getConsumoPorPar(talla)
                    .multiply(CalculadoraConsumo.PARES_POR_DOCENA)
                    .multiply(material.getCostoPromedio())
                    .setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
        }
        BigDecimal cantidadDocena = CalculadoraConsumo.BASE_DOCENA.equals(
                CalculadoraConsumo.normalizarBase(baseConsumo))
                ? cantidadOriginal
                : cantidadOriginal.multiply(CalculadoraConsumo.PARES_POR_DOCENA);
        return cantidadDocena.multiply(material.getCostoPromedio())
                .setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
    }

    public boolean tieneConsumoTalla(Talla talla) {
        return buscarConsumoTalla(talla).isPresent();
    }

    private java.util.Optional<ConsumoFichaTalla> buscarConsumoTalla(Talla talla) {
        if (talla == null || talla.getIdTalla() == null) {
            return java.util.Optional.empty();
        }
        return consumosPorTalla.stream()
                .filter(c -> c.getTalla() != null && talla.getIdTalla().equals(c.getTalla().getIdTalla()))
                .findFirst();
    }

    public void agregarConsumoTalla(ConsumoFichaTalla consumo) {
        consumo.setDetalleFicha(this);
        consumosPorTalla.removeIf(c -> c.getTalla() != null
                && consumo.getTalla() != null
                && c.getTalla().getIdTalla() != null
                && c.getTalla().getIdTalla().equals(consumo.getTalla().getIdTalla()));
        consumosPorTalla.add(consumo);
    }

    public Integer getIdDetalleFicha() { return idDetalleFicha; }
    public FichaTecnica getFicha() { return ficha; }
    public void setFicha(FichaTecnica ficha) { this.ficha = ficha; }
    public Material getMaterial() { return material; }
    public void setMaterial(Material material) { this.material = material; }
    public BigDecimal getCantidadOriginal() { return cantidadOriginal; }
    public void setCantidadOriginal(BigDecimal cantidadOriginal) { this.cantidadOriginal = cantidadOriginal; }
    public String getBaseConsumo() { return baseConsumo == null ? CalculadoraConsumo.BASE_PAR : baseConsumo; }
    public void setBaseConsumo(String baseConsumo) { this.baseConsumo = CalculadoraConsumo.normalizarBase(baseConsumo); }
    public void setConsumoPorPar(BigDecimal consumoPorPar) { this.consumoPorPar = consumoPorPar; }
    public void setCantidadPorPar(BigDecimal cantidadPorPar) {
        this.cantidadOriginal = cantidadPorPar;
        this.baseConsumo = CalculadoraConsumo.BASE_PAR;
        this.consumoPorPar = CalculadoraConsumo.porPar(cantidadPorPar, this.baseConsumo);
    }
    public List<ConsumoFichaTalla> getConsumosPorTalla() { return consumosPorTalla; }
    public String getBaseConsumoLegible() {
        return CalculadoraConsumo.BASE_DOCENA.equals(getBaseConsumo()) ? "docena" : "par";
    }
}
