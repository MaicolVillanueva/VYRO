package com.vyro.app.entity;

import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "detalle_orden_produccion")
public class DetalleOrdenProduccion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle_op")
    private Integer idDetalleOp;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_orden_produccion", nullable = false)
    private OrdenProduccion ordenProduccion;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_variante", nullable = false)
    private ProductoVariante variante;

    @ManyToOne(optional = false)
    @JoinColumn(name = "id_ficha", nullable = false)
    private FichaTecnica ficha;

    @Column(name = "cantidad_solicitada", nullable = false)
    private Integer cantidadSolicitada;

    @Column(name = "cantidad_producida", nullable = false)
    private Integer cantidadProducida = 0;

    @Column(name = "cantidad_pendiente", nullable = false)
    private Integer cantidadPendiente;

    @Column(nullable = false, length = 30)
    private String estado = "PENDIENTE";

    @OneToMany(mappedBy = "detalleOp")
    private List<RequerimientoMaterialOp> requerimientos = new ArrayList<>();

    @OneToMany(mappedBy = "detalleOp")
    @OrderBy("idLote DESC")
    private List<LoteProduccion> lotes = new ArrayList<>();

    public int getParesEnProceso() {
        return lotes.stream()
                .filter(l -> !"TERMINADO".equals(l.getEstado()) && !"CANCELADO".equals(l.getEstado()))
                .mapToInt(LoteProduccion::getCantidadProgramada)
                .sum();
    }

    public int getParesSinLote() {
        int restante = cantidadSolicitada - cantidadProducida - getParesEnProceso();
        return Math.max(restante, 0);
    }

    public Integer getIdDetalleOp() { return idDetalleOp; }
    public OrdenProduccion getOrdenProduccion() { return ordenProduccion; }
    public void setOrdenProduccion(OrdenProduccion ordenProduccion) { this.ordenProduccion = ordenProduccion; }
    public ProductoVariante getVariante() { return variante; }
    public void setVariante(ProductoVariante variante) { this.variante = variante; }
    public FichaTecnica getFicha() { return ficha; }
    public void setFicha(FichaTecnica ficha) { this.ficha = ficha; }
    public Integer getCantidadSolicitada() { return cantidadSolicitada; }
    public void setCantidadSolicitada(Integer cantidadSolicitada) { this.cantidadSolicitada = cantidadSolicitada; }
    public Integer getCantidadProducida() { return cantidadProducida; }
    public void setCantidadProducida(Integer cantidadProducida) { this.cantidadProducida = cantidadProducida; }
    public Integer getCantidadPendiente() { return cantidadPendiente; }
    public void setCantidadPendiente(Integer cantidadPendiente) { this.cantidadPendiente = cantidadPendiente; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public List<RequerimientoMaterialOp> getRequerimientos() { return requerimientos; }
    public List<LoteProduccion> getLotes() { return lotes; }
}