package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import com.vyro.app.util.CalculadoraConsumo;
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
    private final TallaRepository tallaRepo;
    private final ConsumoFichaTallaRepository consumoFichaTallaRepo;

    public FichaTecnicaService(FichaTecnicaRepository fichaRepo,
                               ModeloRepository modeloRepo,
                               MaterialRepository materialRepo,
                               InventarioMaterialRepository inventarioMaterialRepo,
                               TallaRepository tallaRepo,
                               ConsumoFichaTallaRepository consumoFichaTallaRepo) {
        this.fichaRepo = fichaRepo;
        this.modeloRepo = modeloRepo;
        this.materialRepo = materialRepo;
        this.inventarioMaterialRepo = inventarioMaterialRepo;
        this.tallaRepo = tallaRepo;
        this.consumoFichaTallaRepo = consumoFichaTallaRepo;
    }

    @Transactional(readOnly = true)
    public List<FichaTecnica> listarTodas() {
        List<FichaTecnica> fichas = fichaRepo.findAllByOrderByEstadoDescModeloNombreAscVersionDesc();
        fichas.forEach(this::inicializarFicha);
        return fichas;
    }

    @Transactional(readOnly = true)
    public List<FichaTecnica> listarActivas() {
        List<FichaTecnica> fichas = fichaRepo.findByEstadoTrueOrderByModeloNombreAsc();
        fichas.forEach(this::inicializarFicha);
        return fichas;
    }

    @Transactional(readOnly = true)
    public Optional<FichaTecnica> buscarPorId(Integer idFicha) {
        Optional<FichaTecnica> ficha = fichaRepo.findById(idFicha);
        ficha.ifPresent(this::inicializarFicha);
        return ficha;
    }

    @Transactional(readOnly = true)
    public Optional<FichaTecnica> buscarActivaPorModelo(Integer idModelo) {
        Optional<FichaTecnica> ficha = fichaRepo.findFirstByModeloIdModeloAndEstadoTrueOrderByVersionDesc(idModelo);
        ficha.ifPresent(this::inicializarFicha);
        return ficha;
    }

    @Transactional
    public void guardarNuevaVersion(Integer idModelo, String observacion,
                                    List<Integer> materialIds, List<BigDecimal> cantidadesPorPar) {
        guardarNuevaVersion(idModelo, observacion, BigDecimal.ZERO, BigDecimal.ZERO,
                materialIds, cantidadesPorPar, null);
    }

    @Transactional
    public void guardarNuevaVersion(Integer idModelo,
                                    String observacion,
                                    BigDecimal costoManoObraPorPar,
                                    BigDecimal otrosGastosPorPar,
                                    List<Integer> materialIds,
                                    List<BigDecimal> cantidadesOriginales,
                                    List<String> basesConsumo) {
        if (materialIds == null || materialIds.isEmpty()) {
            throw new IllegalArgumentException("Agrega al menos un material a la ficha técnica.");
        }

        Modelo modelo = modeloRepo.findById(idModelo)
                .orElseThrow(() -> new IllegalArgumentException("Modelo no encontrado."));

        BigDecimal manoObra = costoManoObraPorPar != null ? costoManoObraPorPar : BigDecimal.ZERO;
        BigDecimal otros = otrosGastosPorPar != null ? otrosGastosPorPar : BigDecimal.ZERO;
        if (manoObra.compareTo(BigDecimal.ZERO) < 0 || otros.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("La mano de obra y los otros gastos no pueden ser negativos.");
        }

        Set<Integer> usados = new HashSet<>();
        List<DetalleFichaTecnica> lineas = new ArrayList<>();

        for (int i = 0; i < materialIds.size(); i++) {
            Integer idMat = materialIds.get(i);
            BigDecimal cant = (cantidadesOriginales != null && i < cantidadesOriginales.size())
                    ? cantidadesOriginales.get(i) : null;
            String base = (basesConsumo != null && i < basesConsumo.size())
                    ? basesConsumo.get(i) : CalculadoraConsumo.BASE_PAR;

            if (idMat == null || cant == null || cant.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Cada material debe tener una cantidad mayor a cero.");
            }
            if (!usados.add(idMat)) {
                throw new IllegalArgumentException("No repitas el mismo material en la ficha; suma su consumo en una sola fila.");
            }

            Material material = materialRepo.findById(idMat)
                    .orElseThrow(() -> new IllegalArgumentException("Material no encontrado."));

            BigDecimal cantidad = cant.setScale(CalculadoraConsumo.ESCALA_CANTIDAD, RoundingMode.HALF_UP);
            String baseNormalizada = CalculadoraConsumo.normalizarBase(base);

            DetalleFichaTecnica det = new DetalleFichaTecnica();
            det.setMaterial(material);
            det.setCantidadOriginal(cantidad);
            det.setBaseConsumo(baseNormalizada);
            det.setConsumoPorPar(CalculadoraConsumo.porPar(cantidad, baseNormalizada));
            lineas.add(det);
        }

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
        nueva.setCostoManoObraPorPar(manoObra.setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP));
        nueva.setOtrosGastosPorPar(otros.setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP));

        for (DetalleFichaTecnica det : lineas) {
            det.setFicha(nueva);
            nueva.getDetalles().add(det);
        }

        fichaRepo.save(nueva);
    }

    /**
     * Agrega o actualiza un consumo especifico por talla. Si el consumo es
     * nulo o cero, elimina el override y la talla vuelve al consumo general.
     */
    @Transactional
    public void guardarConsumoTalla(Integer idFicha, Integer idDetalleFicha,
                                    Integer idTalla, BigDecimal consumoPorPar) {
        FichaTecnica ficha = fichaRepo.findById(idFicha)
                .orElseThrow(() -> new IllegalArgumentException("Ficha técnica no encontrada."));
        if (!Boolean.TRUE.equals(ficha.getEstado())) {
            throw new IllegalArgumentException("Solo se puede configurar el consumo de una ficha activa.");
        }
        DetalleFichaTecnica detalle = ficha.getDetalles().stream()
                .filter(d -> d.getIdDetalleFicha().equals(idDetalleFicha))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("La línea de material no pertenece a esta ficha."));

        if (consumoPorPar == null || consumoPorPar.compareTo(BigDecimal.ZERO) <= 0) {
            detalle.getConsumosPorTalla().removeIf(c -> c.getTalla() != null
                    && c.getTalla().getIdTalla().equals(idTalla));
            fichaRepo.save(ficha);
            return;
        }

        Talla talla = tallaRepo.findById(idTalla)
                .orElseThrow(() -> new IllegalArgumentException("Talla no encontrada."));
        ConsumoFichaTalla consumo = detalle.getConsumosPorTalla().stream()
                .filter(c -> c.getTalla() != null && c.getTalla().getIdTalla().equals(idTalla))
                .findFirst()
                .orElseGet(ConsumoFichaTalla::new);
        consumo.setTalla(talla);
        consumo.setConsumoPorPar(consumoPorPar.setScale(CalculadoraConsumo.ESCALA_CANTIDAD, RoundingMode.HALF_UP));
        detalle.agregarConsumoTalla(consumo);
        fichaRepo.save(ficha);
    }

    public ResultadoSimulacion simularProduccion(Integer idModelo, Integer paresObjetivo) {
        if (paresObjetivo == null || paresObjetivo <= 0) {
            throw new IllegalArgumentException("La cantidad de pares a simular debe ser mayor a cero.");
        }
        return simularProduccion(idModelo, BigDecimal.valueOf(paresObjetivo), CalculadoraConsumo.BASE_PAR);
    }

    @Transactional(readOnly = true)
    public ResultadoSimulacion simularProduccion(Integer idModelo, BigDecimal cantidad, String base) {
        if (cantidad == null || cantidad.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("La cantidad a simular debe ser mayor a cero.");
        }

        String baseNormalizada = CalculadoraConsumo.normalizarBase(base);
        BigDecimal paresCalculados = CalculadoraConsumo.BASE_DOCENA.equals(baseNormalizada)
                ? cantidad.multiply(CalculadoraConsumo.PARES_POR_DOCENA)
                : cantidad;
        int paresObjetivo = paresCalculados.setScale(0, RoundingMode.HALF_UP).intValue();
        if (paresObjetivo <= 0) {
            throw new IllegalArgumentException("La cantidad equivale a cero pares.");
        }

        FichaTecnica ficha = buscarActivaPorModelo(idModelo)
                .orElseThrow(() -> new IllegalArgumentException("Ese modelo aún no tiene una ficha técnica activa."));

        List<LineaSimulacion> lineas = new ArrayList<>();
        int maxParesPosibles = Integer.MAX_VALUE;
        int maxDocenasCompletas = Integer.MAX_VALUE;
        String materialLimitantePares = null;
        String materialLimitanteDocenas = null;

        for (DetalleFichaTecnica det : ficha.getDetalles()) {
            BigDecimal requerido = det.getConsumoRequerido(paresObjetivo);
            BigDecimal disponible = inventarioMaterialRepo.findByMaterialIdMaterial(det.getMaterial().getIdMaterial())
                    .map(InventarioMaterial::getStockActual)
                    .orElse(BigDecimal.ZERO);

            BigDecimal faltante = requerido.subtract(disponible);
            if (faltante.compareTo(BigDecimal.ZERO) < 0) {
                faltante = BigDecimal.ZERO;
            }

            int paresConMaterial = CalculadoraConsumo.paresMaximos(
                    disponible, det.getCantidadOriginal(), det.getBaseConsumo());
            int docenasConMaterial = CalculadoraConsumo.docenasCompletas(
                    disponible, det.getCantidadOriginal(), det.getBaseConsumo());
            BigDecimal sobrante = CalculadoraConsumo.sobranteTrasDocenas(
                    disponible, det.getCantidadOriginal(), det.getBaseConsumo(), docenasConMaterial);

            if (paresConMaterial < maxParesPosibles) {
                maxParesPosibles = paresConMaterial;
                materialLimitantePares = det.getMaterial().getNombre();
            }
            if (docenasConMaterial < maxDocenasCompletas) {
                maxDocenasCompletas = docenasConMaterial;
                materialLimitanteDocenas = det.getMaterial().getNombre();
            }

            lineas.add(new LineaSimulacion(
                    det.getMaterial(),
                    det.getCantidadOriginal(),
                    det.getBaseConsumo(),
                    det.getConsumoPorPar(),
                    det.getConsumoPorDocena(),
                    requerido,
                    disponible,
                    faltante,
                    paresConMaterial,
                    docenasConMaterial,
                    sobrante,
                    det.getCostoPorPar(),
                    det.getCostoPorDocena()
            ));
        }

        if (maxParesPosibles == Integer.MAX_VALUE) maxParesPosibles = 0;
        if (maxDocenasCompletas == Integer.MAX_VALUE) maxDocenasCompletas = 0;

        BigDecimal costoMateriales = ficha.getCostoMaterialesPorPar()
                .multiply(BigDecimal.valueOf(paresObjetivo))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal costoManoObra = ficha.getCostoManoObraPorPar()
                .multiply(BigDecimal.valueOf(paresObjetivo))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal otrosGastos = ficha.getOtrosGastosPorPar()
                .multiply(BigDecimal.valueOf(paresObjetivo))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal costoTotal = costoMateriales.add(costoManoObra).add(otrosGastos)
                .setScale(2, RoundingMode.HALF_UP);

        return new ResultadoSimulacion(
                ficha,
                cantidad,
                baseNormalizada,
                paresObjetivo,
                maxParesPosibles,
                maxDocenasCompletas,
                Math.max(paresObjetivo - maxParesPosibles, 0),
                materialLimitantePares,
                materialLimitanteDocenas,
                costoMateriales,
                costoManoObra,
                otrosGastos,
                costoTotal,
                lineas
        );
    }

    private void inicializarFicha(FichaTecnica ficha) {
        if (ficha == null) return;
        if (ficha.getModelo() != null) {
            ficha.getModelo().getNombre();
        }
        ficha.getDetalles().forEach(det -> {
            if (det.getMaterial() != null) {
                det.getMaterial().getNombre();
                if (det.getMaterial().getUnidad() != null) {
                    det.getMaterial().getUnidad().getAbreviatura();
                }
            }
            det.getConsumosPorTalla().forEach(consumo -> {
                if (consumo.getTalla() != null) {
                    consumo.getTalla().getNombre();
                }
            });
        });
    }

    public record LineaSimulacion(
            Material material,
            BigDecimal cantidadOriginal,
            String baseConsumo,
            BigDecimal consumoPorPar,
            BigDecimal consumoPorDocena,
            BigDecimal requerido,
            BigDecimal disponible,
            BigDecimal faltante,
            int paresPosibles,
            int docenasPosibles,
            BigDecimal sobrante,
            BigDecimal costoPorPar,
            BigDecimal costoPorDocena
    ) {
        public boolean isSuficiente() {
            return faltante.compareTo(BigDecimal.ZERO) == 0;
        }
    }

    public record ResultadoSimulacion(
            FichaTecnica ficha,
            BigDecimal cantidadSolicitada,
            String baseSolicitada,
            int paresObjetivo,
            int maxParesPosibles,
            int maxDocenasCompletas,
            int paresPendientes,
            String materialLimitantePares,
            String materialLimitanteDocenas,
            BigDecimal costoMaterialesEstimado,
            BigDecimal costoManoObraEstimado,
            BigDecimal otrosGastosEstimados,
            BigDecimal costoTotalEstimado,
            List<LineaSimulacion> lineas
    ) {
        public boolean isCompleto() {
            return paresPendientes == 0;
        }

        public String getMaterialLimitante() {
            return materialLimitanteDocenas != null ? materialLimitanteDocenas : materialLimitantePares;
        }
    }
}
