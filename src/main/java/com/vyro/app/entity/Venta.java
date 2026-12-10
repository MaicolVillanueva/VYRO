package com.vyro.app.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "venta")
public class Venta {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_venta")
    private Integer idVenta;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_cliente", nullable = false)
    private Cliente cliente;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    @ManyToOne
    @JoinColumn(name = "id_pedido")
    private Pedido pedido;

    @Column(nullable = false, unique = true, length = 30)
    private String codigo;

    @Column(nullable = false)
    private LocalDateTime fecha = LocalDateTime.now();

    @Column(name = "tipo_venta", nullable = false, length = 20)
    private String tipoVenta = "CONTADO";

    @Column(name = "fecha_vencimiento")
    private LocalDate fechaVencimiento;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    @Column(name = "estado_pago", nullable = false, length = 20)
    private String estadoPago = "PENDIENTE";

    @Column(nullable = false, length = 20)
    private String estado = "ACTIVA";

    @OneToMany(mappedBy = "venta", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<DetalleVenta> detalles = new ArrayList<>();

    @OneToMany(mappedBy = "venta", cascade = CascadeType.ALL)
    @OrderBy("fecha DESC")
    private List<PagoCliente> pagos = new ArrayList<>();

    public void agregarDetalle(DetalleVenta detalle) {
        detalle.setVenta(this);
        this.detalles.add(detalle);
    }

    public BigDecimal getTotalPagado() {
        return pagos.stream()
                .map(PagoCliente::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal getSaldoPendiente() {
        BigDecimal saldo = total.subtract(getTotalPagado());
        return saldo.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : saldo;
    }

    public long getDiasAtraso() {
        if (fechaVencimiento != null
                && getSaldoPendiente().compareTo(BigDecimal.ZERO) > 0
                && LocalDate.now().isAfter(fechaVencimiento)) {
            return ChronoUnit.DAYS.between(fechaVencimiento, LocalDate.now());
        }
        return 0;
    }

    public String getEstadoCalculado() {
        BigDecimal saldo = getSaldoPendiente();
        if (saldo.compareTo(BigDecimal.ZERO) <= 0) return "PAGADO";
        if (getDiasAtraso() > 0) return "VENCIDO";
        if (getTotalPagado().compareTo(BigDecimal.ZERO) > 0) return "PARCIAL";
        return "PENDIENTE";
    }

    public int getTotalPares() {
        return detalles.stream().mapToInt(DetalleVenta::getCantidad).sum();
    }

    public BigDecimal getTotalDocenasEquivalentes() {
        return BigDecimal.valueOf(getTotalPares())
                .divide(BigDecimal.valueOf(12), 2, java.math.RoundingMode.HALF_UP);
    }

    public Integer getIdVenta() { return idVenta; }
    public Cliente getCliente() { return cliente; }
    public void setCliente(Cliente cliente) { this.cliente = cliente; }
    public Usuario getUsuario() { return usuario; }
    public void setUsuario(Usuario usuario) { this.usuario = usuario; }
    public Pedido getPedido() { return pedido; }
    public void setPedido(Pedido pedido) { this.pedido = pedido; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
    public LocalDateTime getFecha() { return fecha; }
    public String getTipoVenta() { return tipoVenta; }
    public void setTipoVenta(String tipoVenta) { this.tipoVenta = tipoVenta; }
    public LocalDate getFechaVencimiento() { return fechaVencimiento; }
    public void setFechaVencimiento(LocalDate fechaVencimiento) { this.fechaVencimiento = fechaVencimiento; }
    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal total) { this.total = total; }
    public String getEstadoPago() { return estadoPago; }
    public void setEstadoPago(String estadoPago) { this.estadoPago = estadoPago; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public List<DetalleVenta> getDetalles() { return detalles; }
    public List<PagoCliente> getPagos() { return pagos; }
}