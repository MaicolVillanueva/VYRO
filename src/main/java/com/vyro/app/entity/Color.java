package com.vyro.app.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "color")
public class Color {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_color")
    private Integer idColor;

    @Column(nullable = false, unique = true, length = 50)
    private String nombre;

    @Column(name = "codigo_hex", length = 30)
    private String codigoHex;

    @Column(nullable = false)
    private Boolean estado = true;

    public String getEstiloSwatch() {
        if (codigoHex == null || codigoHex.isBlank()) {
            return "background: #64748b;";
        }
        String[] tonos = codigoHex.split(",");
        if (tonos.length == 1) {
            return "background: " + tonos[0].trim() + ";";
        } else if (tonos.length == 2) {
            return "background: linear-gradient(135deg, " + tonos[0].trim() + " 50%, " + tonos[1].trim() + " 50%);";
        } else {
            return "background: conic-gradient(" + tonos[0].trim() + " 0deg 120deg, "
                    + tonos[1].trim() + " 120deg 240deg, "
                    + tonos[2].trim() + " 240deg 360deg);";
        }
    }

    public Integer getIdColor() { return idColor; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getCodigoHex() { return codigoHex; }
    public void setCodigoHex(String codigoHex) { this.codigoHex = codigoHex; }
    public Boolean getEstado() { return estado; }
    public void setEstado(Boolean estado) { this.estado = estado; }
}