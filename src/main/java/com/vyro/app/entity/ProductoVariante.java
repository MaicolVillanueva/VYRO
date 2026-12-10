package com.vyro.app.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(
    name = "producto_variante",
    uniqueConstraints = @UniqueConstraint(columnNames = {"id_modelo", "id_talla", "id_color"})
)
public class ProductoVariante {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_variante")
    private Integer idVariante;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_modelo", nullable = false)
    private Modelo modelo;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_talla", nullable = false)
    private Talla talla;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_color", nullable = false)
    private Color color;

    @Column(name = "codigo_sku", nullable = false, unique = true, length = 50)
    private String codigoSku;

    @Column(name = "precio_venta", precision = 18, scale = 8)
    private BigDecimal precioVenta;

    @Column(name = "imagen_url", length = 500)
    private String imagenUrl;

    @Column(nullable = false)
    private Boolean estado = true;

    public BigDecimal getPrecioEfectivo() {
        return precioVenta != null ? precioVenta : modelo.getPrecioVentaPorPar();
    }

    public BigDecimal getPrecioEfectivoPorDocena() {
        if (precioVenta != null) {
            return precioVenta.multiply(BigDecimal.valueOf(12))
                    .setScale(2, java.math.RoundingMode.HALF_UP);
        }
        return modelo != null
                ? modelo.getPrecioVentaPorDocena()
                : BigDecimal.ZERO.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    public String getImagenEfectiva() {
        if (imagenUrl != null && !imagenUrl.isBlank()) {
            return imagenUrl;
        }
        return modelo != null ? modelo.getImagenUrl() : null;
    }

    public Integer getIdVariante() { return idVariante; }
    public Modelo getModelo() { return modelo; }
    public void setModelo(Modelo modelo) { this.modelo = modelo; }
    public Talla getTalla() { return talla; }
    public void setTalla(Talla talla) { this.talla = talla; }
    public Color getColor() { return color; }
    public void setColor(Color color) { this.color = color; }
    public String getCodigoSku() { return codigoSku; }
    public void setCodigoSku(String codigoSku) { this.codigoSku = codigoSku; }
    public BigDecimal getPrecioVenta() { return precioVenta; }
    public void setPrecioVenta(BigDecimal precioVenta) { this.precioVenta = precioVenta; }
    public String getImagenUrl() { return imagenUrl; }
    public void setImagenUrl(String imagenUrl) { this.imagenUrl = imagenUrl; }
    public Boolean getEstado() { return estado; }
    public void setEstado(Boolean estado) { this.estado = estado; }
}