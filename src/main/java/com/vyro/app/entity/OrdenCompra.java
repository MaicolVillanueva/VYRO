package com.vyro.app.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orden_compra")
public class OrdenCompra {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_orden_compra")
    private Integer idOrdenCompra;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_proveedor", nullable = false)
    private Proveedor proveedor;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    @Column(nullable = false, unique = true, length = 30)
    private String codigo;

    @Column(name = "fecha_orden", nullable = false)
    private LocalDateTime fechaOrden = LocalDateTime.now();

    @Column(name = "fecha_estimada")
    private LocalDate fechaEstimada;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    @Column(nullable = false, length = 30)
    private String estado = "SOLICITADA";

    @Column(length = 500)
    private String observacion;

    @OneToMany(mappedBy = "ordenCompra", cascade = CascadeType.ALL)
    private List<DetalleOrdenCompra> detalles = new ArrayList<>();

    @OneToMany(mappedBy = "ordenCompra")
    @OrderBy("fechaRecepcion DESC")
    private List<RecepcionCompra> recepciones = new ArrayList<>();

    public boolean isPuedeRecibir() {
        return !"RECIBIDA".equals(estado) && !"CANCELADA".equals(estado);
    }

    public boolean isTieneRecepciones() {
        return detalles.stream()
                .anyMatch(d -> d.getCantidadRecibida().compareTo(BigDecimal.ZERO) > 0);
    }

    public String getEstadoLegible() {
        if (estado == null) return "-";
        return switch (estado) {
            case "SOLICITADA" -> "Solicitada";
            case "APROBADA" -> "Aprobada";
            case "PEDIDA" -> "Pedida";
            case "RECIBIDA_PARCIAL" -> "Recibida parcial";
            case "RECIBIDA" -> "Recibida";
            case "CANCELADA" -> "Cancelada";
            default -> estado;
        };
    }

    public Integer getIdOrdenCompra() { return idOrdenCompra; }
    public Proveedor getProveedor() { return proveedor; }
    public void setProveedor(Proveedor proveedor) { this.proveedor = proveedor; }
    public Usuario getUsuario() { return usuario; }
    public void setUsuario(Usuario usuario) { this.usuario = usuario; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
    public LocalDateTime getFechaOrden() { return fechaOrden; }
    public LocalDate getFechaEstimada() { return fechaEstimada; }
    public void setFechaEstimada(LocalDate fechaEstimada) { this.fechaEstimada = fechaEstimada; }
    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal total) { this.total = total; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
    public List<DetalleOrdenCompra> getDetalles() { return detalles; }
    public List<RecepcionCompra> getRecepciones() { return recepciones; }
}