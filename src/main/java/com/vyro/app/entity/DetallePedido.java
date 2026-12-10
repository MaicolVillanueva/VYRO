package com.vyro.app.entity;

import com.vyro.app.util.CalculadoraConsumo;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "detalle_pedido")
public class DetallePedido {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle_pedido")
    private Integer idDetallePedido;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_pedido", nullable = false)
    private Pedido pedido;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_variante", nullable = false)
    private ProductoVariante variante;

    @Column(nullable = false)
    private Integer cantidad;

    /** Precio tal como se ingreso (por par o por docena). */
    @Column(name = "precio_original", nullable = false, precision = 18, scale = 8)
    private BigDecimal precioOriginal;

    /** PAR o DOCENA. */
    @Column(name = "base_precio", nullable = false, length = 10)
    private String basePrecio = CalculadoraConsumo.BASE_PAR;

    /** Precio normalizado por par para totales e inventario. */
    @Column(name = "precio_unitario", nullable = false, precision = 18, scale = 8)
    private BigDecimal precioUnitario;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal subtotal;

    public BigDecimal getPrecioOriginalEfectivo() {
        return precioOriginal != null ? precioOriginal : precioUnitario;
    }

    public String getBasePrecioLegible() {
        return CalculadoraConsumo.BASE_DOCENA.equals(CalculadoraConsumo.normalizarBase(basePrecio))
                ? "docena" : "par";
    }

    public Integer getIdDetallePedido() { return idDetallePedido; }
    public Pedido getPedido() { return pedido; }
    public void setPedido(Pedido pedido) { this.pedido = pedido; }
    public ProductoVariante getVariante() { return variante; }
    public void setVariante(ProductoVariante variante) { this.variante = variante; }
    public Integer getCantidad() { return cantidad; }
    public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }
    public BigDecimal getPrecioOriginal() { return precioOriginal; }
    public void setPrecioOriginal(BigDecimal precioOriginal) { this.precioOriginal = precioOriginal; }
    public String getBasePrecio() { return CalculadoraConsumo.normalizarBase(basePrecio); }
    public void setBasePrecio(String basePrecio) { this.basePrecio = CalculadoraConsumo.normalizarBase(basePrecio); }
    public BigDecimal getPrecioUnitario() { return precioUnitario; }
    public void setPrecioUnitario(BigDecimal precioUnitario) { this.precioUnitario = precioUnitario; }
    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
}