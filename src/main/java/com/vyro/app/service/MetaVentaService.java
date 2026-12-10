package com.vyro.app.service;

import com.vyro.app.entity.DetalleVenta;
import com.vyro.app.entity.MetaVenta;
import com.vyro.app.entity.Venta;
import com.vyro.app.repository.MetaVentaRepository;
import com.vyro.app.repository.VentaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

@Service
public class MetaVentaService {

    private final MetaVentaRepository metaRepo;
    private final VentaRepository ventaRepo;

    public MetaVentaService(MetaVentaRepository metaRepo, VentaRepository ventaRepo) {
        this.metaRepo = metaRepo;
        this.ventaRepo = ventaRepo;
    }

    @Transactional(readOnly = true)
    public List<MetaVenta> listarTodas() {
        return metaRepo.findAllByOrderByAnioDescMesDesc();
    }

    @Transactional
    public void guardarMeta(Integer anio, Integer mes, Integer metaPares, BigDecimal metaIngresos,
                            BigDecimal crecimientoEsperadoPct, Integer diasOperativosSemana, String observacion) {
        if (anio == null || mes == null || mes < 1 || mes > 12) {
            throw new IllegalArgumentException("Selecciona un año y mes válidos.");
        }
        int pares = metaPares != null ? metaPares : 0;
        BigDecimal ingresos = metaIngresos != null ? metaIngresos : BigDecimal.ZERO;
        if (pares <= 0 && ingresos.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Define al menos una meta de pares o de ingresos mayor a cero.");
        }
        int diasSem = (diasOperativosSemana != null && diasOperativosSemana >= 1 && diasOperativosSemana <= 7)
                ? diasOperativosSemana : 6;

        MetaVenta meta = metaRepo.findByAnioAndMes(anio, mes).orElseGet(MetaVenta::new);
        meta.setAnio(anio);
        meta.setMes(mes);
        meta.setMetaPares(pares);
        meta.setMetaIngresos(ingresos);
        meta.setCrecimientoEsperadoPct(crecimientoEsperadoPct != null ? crecimientoEsperadoPct : BigDecimal.ZERO);
        meta.setDiasOperativosSemana(diasSem);
        meta.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : null);
        metaRepo.save(meta);
    }

    @Transactional(readOnly = true)
    public ResumenMeta obtenerResumenMes(int anio, int mes) {
        MetaVenta meta = metaRepo.findByAnioAndMes(anio, mes).orElse(null);
        List<Venta> ventasActivas = ventaRepo.findByEstadoOrderByFechaDesc("ACTIVA");

        YearMonth ym = YearMonth.of(anio, mes);
        LocalDate inicioMes = ym.atDay(1);
        LocalDate finMes = ym.atEndOfMonth();

        TotalesPeriodo actual = sumarPeriodo(ventasActivas, inicioMes, finMes);

        int metaPares = meta != null ? meta.getMetaPares() : 0;
        BigDecimal metaIngresos = meta != null ? meta.getMetaIngresos() : BigDecimal.ZERO;
        int diasSem = meta != null ? meta.getDiasOperativosSemana() : 6;

        int diasOperativosMes = contarDiasOperativos(inicioMes, finMes, diasSem);
        LocalDate hoy = LocalDate.now();
        int diasRestantes;
        if (hoy.isBefore(inicioMes)) {
            diasRestantes = diasOperativosMes;
        } else if (hoy.isAfter(finMes)) {
            diasRestantes = 0;
        } else {
            diasRestantes = contarDiasOperativos(hoy, finMes, diasSem);
        }

        int faltantePares = Math.max(metaPares - actual.pares(), 0);
        BigDecimal faltanteIngresos = metaIngresos.subtract(actual.ingresos()).max(BigDecimal.ZERO);

        BigDecimal pctPares = metaPares > 0
                ? BigDecimal.valueOf(actual.pares() * 100.0).divide(BigDecimal.valueOf(metaPares), 1, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        BigDecimal pctIngresos = metaIngresos.compareTo(BigDecimal.ZERO) > 0
                ? actual.ingresos().multiply(BigDecimal.valueOf(100)).divide(metaIngresos, 1, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        BigDecimal semanasMes = BigDecimal.valueOf(Math.max(diasOperativosMes / (double) diasSem, 1.0));
        BigDecimal metaSemanalPares = metaPares > 0
                ? BigDecimal.valueOf(metaPares).divide(semanasMes, 1, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        BigDecimal metaSemanalIngresos = metaIngresos.compareTo(BigDecimal.ZERO) > 0
                ? metaIngresos.divide(semanasMes, 2, RoundingMode.HALF_UP) : BigDecimal.ZERO;

        BigDecimal metaDiariaBasePares = (metaPares > 0 && diasOperativosMes > 0)
                ? BigDecimal.valueOf(metaPares).divide(BigDecimal.valueOf(diasOperativosMes), 1, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        BigDecimal metaDiariaBaseIngresos = (metaIngresos.compareTo(BigDecimal.ZERO) > 0 && diasOperativosMes > 0)
                ? metaIngresos.divide(BigDecimal.valueOf(diasOperativosMes), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        BigDecimal nuevaDiariaPares = (faltantePares > 0 && diasRestantes > 0)
                ? BigDecimal.valueOf(faltantePares).divide(BigDecimal.valueOf(diasRestantes), 1, RoundingMode.CEILING)
                : BigDecimal.ZERO;
        BigDecimal nuevaDiariaIngresos = (faltanteIngresos.compareTo(BigDecimal.ZERO) > 0 && diasRestantes > 0)
                ? faltanteIngresos.divide(BigDecimal.valueOf(diasRestantes), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        return new ResumenMeta(
                meta, anio, mes, actual.pares(), actual.ingresos(),
                metaPares, metaIngresos, faltantePares, faltanteIngresos,
                pctPares, pctIngresos, diasOperativosMes, diasRestantes,
                metaSemanalPares, metaSemanalIngresos,
                metaDiariaBasePares, metaDiariaBaseIngresos,
                nuevaDiariaPares, nuevaDiariaIngresos
        );
    }

    @Transactional(readOnly = true)
    public List<ComparativaPeriodo> obtenerComparativasCrecimiento() {
        List<Venta> ventas = ventaRepo.findByEstadoOrderByFechaDesc("ACTIVA");
        LocalDate hoy = LocalDate.now();

        // 1. Día vs Ayer
        TotalesPeriodo hoyTot = sumarPeriodo(ventas, hoy, hoy);
        TotalesPeriodo ayerTot = sumarPeriodo(ventas, hoy.minusDays(1), hoy.minusDays(1));

        // 2. Últimos 7 días vs 7 días previos
        TotalesPeriodo semAct = sumarPeriodo(ventas, hoy.minusDays(6), hoy);
        TotalesPeriodo semAnt = sumarPeriodo(ventas, hoy.minusDays(13), hoy.minusDays(7));

        // 3. Mes actual vs Mes anterior
        YearMonth ymAct = YearMonth.from(hoy);
        YearMonth ymAnt = ymAct.minusMonths(1);
        TotalesPeriodo mesAct = sumarPeriodo(ventas, ymAct.atDay(1), ymAct.atEndOfMonth());
        TotalesPeriodo mesAnt = sumarPeriodo(ventas, ymAnt.atDay(1), ymAnt.atEndOfMonth());

        // 4. Año actual vs Año anterior
        TotalesPeriodo anioAct = sumarPeriodo(ventas, LocalDate.of(hoy.getYear(), 1, 1), LocalDate.of(hoy.getYear(), 12, 31));
        TotalesPeriodo anioAnt = sumarPeriodo(ventas, LocalDate.of(hoy.getYear() - 1, 1, 1), LocalDate.of(hoy.getYear() - 1, 12, 31));

        return List.of(
                crearComparativa("Hoy vs. Ayer", hoyTot, ayerTot),
                crearComparativa("Últimos 7 días vs. 7 días previos", semAct, semAnt),
                crearComparativa("Mes actual vs. Mes anterior", mesAct, mesAnt),
                crearComparativa("Año actual vs. Año anterior", anioAct, anioAnt)
        );
    }

    private ComparativaPeriodo crearComparativa(String titulo, TotalesPeriodo actual, TotalesPeriodo anterior) {
        BigDecimal varIngresos = calcularVariacion(actual.ingresos(), anterior.ingresos());
        BigDecimal varPares = calcularVariacion(BigDecimal.valueOf(actual.pares()), BigDecimal.valueOf(anterior.pares()));

        String tendencia;
        if (varIngresos.compareTo(BigDecimal.ONE) > 0) {
            tendencia = "CRECIMIENTO";
        } else if (varIngresos.compareTo(BigDecimal.valueOf(-1)) < 0) {
            tendencia = "DISMINUCION";
        } else {
            tendencia = "ESTABILIDAD";
        }
        return new ComparativaPeriodo(titulo, actual.pares(), anterior.pares(),
                actual.ingresos(), anterior.ingresos(), varPares, varIngresos, tendencia);
    }

    private BigDecimal calcularVariacion(BigDecimal actual, BigDecimal anterior) {
        if (anterior.compareTo(BigDecimal.ZERO) == 0) {
            return actual.compareTo(BigDecimal.ZERO) > 0 ? BigDecimal.valueOf(100) : BigDecimal.ZERO;
        }
        return actual.subtract(anterior)
                .multiply(BigDecimal.valueOf(100))
                .divide(anterior, 1, RoundingMode.HALF_UP);
    }

    private TotalesPeriodo sumarPeriodo(List<Venta> ventas, LocalDate desde, LocalDate hasta) {
        int pares = 0;
        BigDecimal ingresos = BigDecimal.ZERO;
        for (Venta v : ventas) {
            LocalDate fv = v.getFecha().toLocalDate();
            if (!fv.isBefore(desde) && !fv.isAfter(hasta)) {
                ingresos = ingresos.add(v.getTotal());
                for (DetalleVenta d : v.getDetalles()) {
                    pares += d.getCantidad();
                }
            }
        }
        return new TotalesPeriodo(pares, ingresos);
    }

    private int contarDiasOperativos(LocalDate desde, LocalDate hasta, int diasPorSemana) {
        int count = 0;
        for (LocalDate d = desde; !d.isAfter(hasta); d = d.plusDays(1)) {
            DayOfWeek dow = d.getDayOfWeek();
            if (dow.getValue() <= diasPorSemana) {
                count++;
            }
        }
        return count;
    }

    private record TotalesPeriodo(int pares, BigDecimal ingresos) {}

    public record ComparativaPeriodo(
            String titulo,
            int paresActual,
            int paresAnterior,
            BigDecimal ingresosActual,
            BigDecimal ingresosAnterior,
            BigDecimal variacionParesPct,
            BigDecimal variacionIngresosPct,
            String tendencia
    ) {}

    public record ResumenMeta(
            MetaVenta meta,
            int anio,
            int mes,
            int paresVendidos,
            BigDecimal ingresosVendidos,
            int metaPares,
            BigDecimal metaIngresos,
            int faltantePares,
            BigDecimal faltanteIngresos,
            BigDecimal pctPares,
            BigDecimal pctIngresos,
            int diasOperativosMes,
            int diasRestantes,
            BigDecimal metaSemanalPares,
            BigDecimal metaSemanalIngresos,
            BigDecimal metaDiariaBasePares,
            BigDecimal metaDiariaBaseIngresos,
            BigDecimal nuevaDiariaPares,
            BigDecimal nuevaDiariaIngresos
    ) {
        public boolean isTieneMeta() { return meta != null; }
        public int getBarraPares() { return Math.min(pctPares.intValue(), 100); }
        public int getBarraIngresos() { return Math.min(pctIngresos.intValue(), 100); }
    }
}