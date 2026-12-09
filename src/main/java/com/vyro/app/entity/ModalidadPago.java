package com.vyro.app.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "modalidad_pago")
public class ModalidadPago {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_modalidad")
    private Integer idModalidad;

    @Column(nullable = false, unique = true, length = 50)
    private String nombre;

    @Column(name = "tipo_calculo", nullable = false, length = 30)
    private String tipoCalculo;

    @Column(nullable = false)
    private Boolean estado = true;

    public Integer getIdModalidad() { return idModalidad; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getTipoCalculo() { return tipoCalculo; }
    public void setTipoCalculo(String tipoCalculo) { this.tipoCalculo = tipoCalculo; }
    public Boolean getEstado() { return estado; }
    public void setEstado(Boolean estado) { this.estado = estado; }
}