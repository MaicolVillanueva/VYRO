package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@Service
public class PedidoService {

    private static final Set<String> ESTADOS_VALIDOS = Set.of(
            "PENDIENTE", "CONFIRMADO", "EN_PRODUCCION", "LISTO", "ENTREGADO", "CANCELADO"
    );

    private final PedidoRepository pedidoRepo;
    private final ClienteRepository clienteRepo;
    private final ProductoVarianteRepository varianteRepo;
    private final UsuarioRepository usuarioRepo;

    public PedidoService(PedidoRepository pedidoRepo,
                         ClienteRepository clienteRepo,
                         ProductoVarianteRepository varianteRepo,
                         UsuarioRepository usuarioRepo) {
        this.pedidoRepo = pedidoRepo;
        this.clienteRepo = clienteRepo;
        this.varianteRepo = varianteRepo;
        this.usuarioRepo = usuarioRepo;
    }

    public List<Pedido> listarPedidos() {
        return pedidoRepo.findAllByOrderByFechaPedidoDesc();
    }

    @Transactional
    public void crearPedido(Integer idCliente, LocalDate fechaEntregaEstimada, String observacion,
                            List<Integer> varianteIds, List<Integer> cantidades,
                            List<BigDecimal> precios, String nombreUsuario) {
        if (varianteIds == null || varianteIds.isEmpty()) {
            throw new IllegalArgumentException("Debes agregar al menos una zapatilla al pedido.");
        }
        if (varianteIds.size() != cantidades.size() || varianteIds.size() != precios.size()) {
            throw new IllegalArgumentException("Los datos del detalle del pedido están incompletos.");
        }

        Cliente cliente = clienteRepo.findById(idCliente)
                .orElseThrow(() -> new IllegalArgumentException("Cliente no encontrado."));
        if (!Boolean.TRUE.equals(cliente.getEstado())) {
            throw new IllegalArgumentException("No se puede registrar un pedido para un cliente inactivo.");
        }

        Usuario usuario = usuarioRepo.findByNombreUsuarioOrCorreo(nombreUsuario, nombreUsuario)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));

        Pedido pedido = new Pedido();
        pedido.setCliente(cliente);
        pedido.setUsuario(usuario);
        pedido.setCodigo(generarCodigoPedido());
        pedido.setFechaEntregaEstimada(fechaEntregaEstimada);
        pedido.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : null);
        pedido.setEstado("PENDIENTE");

        BigDecimal total = BigDecimal.ZERO;

        for (int i = 0; i < varianteIds.size(); i++) {
            Integer idVariante = varianteIds.get(i);
            Integer cantidad = cantidades.get(i);
            BigDecimal precio = precios.get(i);

            if (idVariante == null || cantidad == null || cantidad <= 0) {
                throw new IllegalArgumentException("Todas las líneas deben tener variante y cantidad mayor a cero.");
            }
            if (precio == null || precio.compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("El precio unitario no puede ser negativo.");
            }

            ProductoVariante variante = varianteRepo.findById(idVariante)
                    .orElseThrow(() -> new IllegalArgumentException("Variante de producto no encontrada."));

            BigDecimal subtotalLinea = precio.multiply(BigDecimal.valueOf(cantidad));

            DetallePedido det = new DetallePedido();
            det.setVariante(variante);
            det.setCantidad(cantidad);
            det.setPrecioUnitario(precio);
            det.setSubtotal(subtotalLinea);

            pedido.agregarDetalle(det);
            total = total.add(subtotalLinea);
        }

        pedido.setSubtotal(total);
        pedido.setTotal(total);
        pedidoRepo.save(pedido);
    }

    @Transactional
    public void cambiarEstado(Integer idPedido, String nuevoEstado) {
        if (!ESTADOS_VALIDOS.contains(nuevoEstado)) {
            throw new IllegalArgumentException("Estado de pedido no válido.");
        }
        Pedido pedido = pedidoRepo.findById(idPedido)
                .orElseThrow(() -> new IllegalArgumentException("Pedido no encontrado."));
        pedido.setEstado(nuevoEstado);
        pedidoRepo.save(pedido);
    }

    private String generarCodigoPedido() {
        long numero = pedidoRepo.count() + 1;
        String codigo = String.format("PED-%04d", numero);
        while (pedidoRepo.existsByCodigo(codigo)) {
            numero++;
            codigo = String.format("PED-%04d", numero);
        }
        return codigo;
    }
}