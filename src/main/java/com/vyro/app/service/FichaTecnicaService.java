package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
public class FichaTecnicaService {

    private final FichaTecnicaRepository fichaRepo;
    private final ModeloRepository modeloRepo;
    private final MaterialRepository materialRepo;
    private final InventarioMaterialRepository inventarioMaterialRepo;

    public FichaTecnicaService(FichaTecnicaRepository fichaRepo,
                               ModeloRepository modeloRepo,
                               MaterialRepository materialRepo,
                               InventarioMaterialRepository inventarioMaterialRepo) {
        this.fichaRepo = fichaRepo;
        this.modeloRepo = modeloRepo;
        this.materialRepo = materialRepo;
        this.inventarioMaterialRepo = inventarioMaterialRepo;
    }

    public List<FichaTecnica> listarTodas() {
        return fichaRepo.findAllByOrderByEstadoDescModeloNombreAscVersionDesc();
    }

    public List<FichaTecnica> listarActivas() {
        return fichaRepo.findByEstadoTrueOrderByModeloNombreAsc();
    }

    public Optional<FichaTecnica> buscarPorId(Integer idFicha) {
        return fichaRepo.findById(idFicha);
    }

    public Optional<FichaTecnica> buscarActivaPorModelo(Integer idModelo) {
        return fichaRepo.findFirstByModeloIdModeloAndEstadoTrueOrderByVersionDesc(idModelo);
    }

    @Transactional
    public void guardarNuevaVersion(Integer idModelo, String observacion,
                                    List<Integer> materialIds, List<BigDecimal> cantidadesPorPar) {
        if (materialIds == null || materialIds.isEmpty()) {
            throw new IllegalArgumentException("Agrega al menos un material a la ficha técnica.");
        }

        Modelo modelo = modeloRepo.findById(idModelo)
                .orElseThrow(() -> new IllegalArgumentException("Modelo no encontrado."));

        // Validar líneas antes de desactivar la ficha previa
        Set<Integer> usados = new HashSet<>();
        List<DetalleFichaTecnica> lineas = new ArrayList<>();

        for (int i = 0; i < materialIds.size(); i++) {
            Integer idMat = materialIds.get(i);
            BigDecimal cant = (cantidadesPorPar != null && i < cantidadesPorPar.size()) ? cantidadesPorPar.get(i) : null;

            if (idMat == null || cant == null || cant.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Cada material debe tener una cantidad por par mayor a cero.");
            }
            if (!usados.add(idMat)) {
                throw new IllegalArgumentException("No repitas el mismo material en la ficha; suma su consumo en una sola fila.");
            }

            Material material = materialRepo.findById(idMat)
                    .orElseThrow(() -> new IllegalArgumentException("Material no encontrado."));

            DetalleFichaTecnica det = new DetalleFichaTecnica();
            det.setMaterial(material);
            det.setCantidadPorPar(cant);
            lineas.add(det);
        }

        // Desactivar cualquier versión activa anterior del mismo modelo
        List<FichaTecnica> previasActivas = fichaRepo.findByModeloIdModeloAndEstadoTrue(idModelo);
        for (FichaTecnica previa : previasActivas) {
            previa.setEstado(false);
            fichaRepo.save(previa);
        }

        int siguienteVersion = fichaRepo.findTopByModeloIdModeloOrderByVersionDesc(idModelo)
                .map(f -> f.getVersion() + 1)
                .orElse(1);

        FichaTecnica nueva = new FichaTecnica();
        nueva.setModelo(modelo);
        nueva.setVersion(siguienteVersion);
        nueva.setEstado(true);
        nueva.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : null);

        for (DetalleFichaTecnica det : lineas) {
            det.setFicha(nueva);
            nueva.getDetalles().add(det);
        }

        fichaRepo.save(nueva);
    }

    public ResultadoSimulacion simularProduccion(Integer idModelo, Integer paresObjetivo) {
        if (paresObjetivo == null || paresObjetivo <= 0) {
            throw new IllegalArgumentException("La cantidad de pares a simular debe ser mayor a cero.");
        }

        FichaTecnica ficha = buscarActivaPorModelo(idModelo)
                .orElseThrow(() -> new IllegalArgumentException("Ese modelo aún no tiene una ficha técnica activa."));

        BigDecimal pares = BigDecimal.valueOf(paresObjetivo);
        List<LineaSimulacion> lineas = new ArrayList<>();
        int maxParesPosibles = paresObjetivo;
        String materialLimitante = null;

        for (DetalleFichaTecnica det : ficha.getDetalles()) {
            BigDecimal requerido = det.getCantidadPorPar().multiply(pares);
            BigDecimal disponible = inventarioMaterialRepo.findByMaterialIdMaterial(det.getMaterial().getIdMaterial())
                    .map(InventarioMaterial::getStockActual)
                    .orElse(BigDecimal.ZERO);

            BigDecimal faltante = requerido.subtract(disponible);
            if (faltante.compareTo(BigDecimal.ZERO) < 0) {
                faltante = BigDecimal.ZERO;
            }

            int paresConEsteMaterial = disponible.divide(det.getCantidadPorPar(), 0, RoundingMode.FLOOR).intValue();
            if (paresConEsteMaterial < maxParesPosibles) {
                maxParesPosibles = paresConEsteMaterial;
                materialLimitante = det.getMaterial().getNombre();
            }

            lineas.add(new LineaSimulacion(
                    det.getMaterial(),
                    det.getCantidadPorPar(),
                    requerido,
                    disponible,
                    faltante,
                    paresConEsteMaterial
            ));
        }

        return new ResultadoSimulacion(
                ficha,
                paresObjetivo,
                Math.max(maxParesPosibles, 0),
                Math.max(paresObjetivo - Math.max(maxParesPosibles, 0), 0),
                materialLimitante,
                ficha.getCostoMaterialesPorPar().multiply(pares).setScale(2, RoundingMode.HALF_UP),
                lineas
        );
    }

    public record LineaSimulacion(
            Material material,
            BigDecimal cantidadPorPar,
            BigDecimal requerido,
            BigDecimal disponible,
            BigDecimal faltante,
            int paresPosibles
    ) {
        public boolean isSuficiente() {
            return faltante.compareTo(BigDecimal.ZERO) == 0;
        }
    }

    public record ResultadoSimulacion(
            FichaTecnica ficha,
            int paresObjetivo,
            int maxParesPosibles,
            int paresPendientes,
            String materialLimitante,
            BigDecimal costoTotalEstimado,
            List<LineaSimulacion> lineas
    ) {
        public boolean isCompleto() {
            return paresPendientes == 0;
        }
    }
}