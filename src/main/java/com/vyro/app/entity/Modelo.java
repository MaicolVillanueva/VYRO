package com.vyro.app.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "modelo")
public class Modelo {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_modelo")
    private Integer idModelo;

    @Column(nullable = false, unique = true, length = 30)
    private String codigo;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(length = 500)
    private String descripcion;

    @Column(name = "precio_base", nullable = false, precision = 18, scale = 8)
    private BigDecimal precioBase = BigDecimal.ZERO;

    /** Indica si el precio que registro el usuario fue por PAR o por DOCENA. */
    @Column(name = "base_precio_venta", nullable = false, length = 10)
    private String basePrecioVenta = "PAR";

    @Column(name = "precio_docena", precision = 18, scale = 2)
    private BigDecimal precioDocena;

    @Column(name = "imagen_url", length = 500)
    private String imagenUrl;

    @Column(nullable = false)
    private Boolean estado = true;

    @Column(name = "fecha_registro", nullable = false)
    private LocalDateTime fechaRegistro = LocalDateTime.now();

    public Integer getIdModelo() { return idModelo; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }
    public BigDecimal getPrecioBase() { return precioBase; }
    public void setPrecioBase(BigDecimal precioBase) { this.precioBase = precioBase; }
    public String getBasePrecioVenta() { return basePrecioVenta == null ? "PAR" : basePrecioVenta; }
    public void setBasePrecioVenta(String basePrecioVenta) { this.basePrecioVenta = "DOCENA".equalsIgnoreCase(basePrecioVenta) ? "DOCENA" : "PAR"; }
    public BigDecimal getPrecioDocena() { return precioDocena; }
    public void setPrecioDocena(BigDecimal precioDocena) { this.precioDocena = precioDocena; }
    public BigDecimal getPrecioVentaPorPar() {
        return precioBase == null ? BigDecimal.ZERO : precioBase;
    }
    public BigDecimal getPrecioVentaPorDocena() {
        if (precioDocena != null) {
            return precioDocena;
        }
        return getPrecioVentaPorPar().multiply(BigDecimal.valueOf(12))
                .setScale(2, java.math.RoundingMode.HALF_UP);
    }
    public String getBasePrecioVentaLegible() {
        return "DOCENA".equals(getBasePrecioVenta()) ? "docena" : "par";
    }
    public String getImagenUrl() { return imagenUrl; }
    public void setImagenUrl(String imagenUrl) { this.imagenUrl = imagenUrl; }
    public Boolean getEstado() { return estado; }
    public void setEstado(Boolean estado) { this.estado = estado; }
    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
}