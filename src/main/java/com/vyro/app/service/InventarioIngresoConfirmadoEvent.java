package com.vyro.app.service;

/**
 * Evento publicado cuando un ingreso de inventario fue confirmado en BD.
 * La renovacion de reservas debe procesarse despues del commit usando el outbox.
 */
public record InventarioIngresoConfirmadoEvent(Long outboxId, Long movimientoId, Integer idVariante, String tipoMovimiento) {
}
