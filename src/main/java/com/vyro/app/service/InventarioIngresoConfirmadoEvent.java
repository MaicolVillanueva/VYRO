package com.vyro.app.service;

/**
 * Evento publicado cuando un ingreso de inventario fue confirmado en BD.
 * La renovaci?n de reservas debe procesarse despu?s del commit.
 */
public record InventarioIngresoConfirmadoEvent(Integer idVariante, String tipoMovimiento) {
}
