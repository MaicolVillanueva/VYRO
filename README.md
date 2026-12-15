# VYRO

Sistema web para la gestión de un taller y comercialización de calzado.

## Módulos principales

- Ventas, pedidos, cobranzas y devoluciones.
- Catálogo de modelos, tallas, colores y variantes (SKU).
- Inventario de productos terminados y materiales.
- Compras y recepciones.
- Fichas técnicas y costos por docena.
- Producción por lotes, etapas y control de calidad.
- Trabajadores, tarifas, avances, liquidaciones y pagos.
- Reportes operativos y exportaciones CSV.

## Regla de negocio de costos

- La producción se gestiona por **docena (12 pares)**.
- La ficha técnica define materiales, mano de obra y otros gastos para una docena.
- **Costo por par = costo total de la docena / 12**.
- El costo promedio es el mismo para todos los pares de la docena.
- Las tallas se conservan para variantes, inventario, pedidos, producción, reservas, ventas, entregas y reportes; **no modifican el costo general**.

## Stack

- Java 21
- Spring Boot 4.2.0
- Spring MVC + Thymeleaf
- Spring Security
- Spring Data JPA / Hibernate
- PostgreSQL
- Flyway
- Maven Wrapper (`mvnw` / `mvnw.cmd`)

## Requisitos

- JDK 21+
- PostgreSQL 14+ (desarrollo/producción)
- Maven Wrapper incluido (no requiere Maven instalado)

## Configuración

### Desarrollo (`dev`, por defecto)

`src/main/resources/application-dev.properties` usa por defecto:

- URL: `jdbc:postgresql://localhost:5433/bd_vyro`
- Usuario: `postgres`
- Contraseña: `12345`
- Admin inicial: `admin` / `admin123` (solo desarrollo)

Puedes sobrescribir con variables de entorno:

- `SPRING_DATASOURCE_URL`
- `SPRING_DATASOURCE_USERNAME`
- `SPRING_DATASOURCE_PASSWORD`
- `ADMIN_PASSWORD`

### Producción (`prod`)

No hay credenciales por defecto. Define:

| Variable | Obligatoria | Descripción |
|---|---:|---|
| `SPRING_PROFILES_ACTIVE` | Sí | `prod` |
| `SPRING_DATASOURCE_URL` | Sí | JDBC PostgreSQL |
| `SPRING_DATASOURCE_USERNAME` | Sí | Usuario DB |
| `SPRING_DATASOURCE_PASSWORD` | Sí | Contraseña DB |
| `ADMIN_PASSWORD` | Sí | Contraseña admin inicial/rotación |
| `ADMIN_USERNAME` | No | Por defecto `admin` |
| `ADMIN_EMAIL` | No | Por defecto `admin@vyro.local` |
| `SESSION_COOKIE_SECURE` | No | Por defecto `true` |
| `PORT` | No | Por defecto `8080` |

## Base de datos y migraciones

Flyway está habilitado por defecto (`spring.flyway.enabled=true`) y usa:

- `classpath:db/migration`
- `baseline-on-migrate=true`
- `baseline-version=0`

Migraciones incluidas:

- `V1__precision_costos_consumos_precios.sql`
- `V2__precio_original_base_pedido_venta.sql`
- `V3__precision_real_y_procedencia_datos.sql`
- `V4__tarifas_modelo_avances_trabajo.sql`
- `V5__reservas_stock_atencion_pedido.sql`
- `V6__snapshot_tarifa_avance_trabajo.sql`

No modifiques migraciones ya aplicadas. Los cambios nuevos deben agregarse como `V7__...`, `V8__...`, etc.

## Ejecución local

Windows:

```bat
mvnw.cmd spring-boot:run
```

Linux/macOS:

```bash
./mvnw spring-boot:run
```

Aplicación: `http://localhost:8080`

## Pruebas

### Suite normal (H2)

```bat
mvnw.cmd test
```

La suite usa H2 en memoria (`src/test/resources/application-test.properties`), con `ddl-auto=create-drop` y Flyway deshabilitado para rapidez.

### Integración PostgreSQL (Flyway + JPA validate + flujo clave)

`PostgresIntegracionTest` se ejecuta solo cuando `SPRING_DATASOURCE_URL` apunta a PostgreSQL (`jdbc:postgresql...`).

```powershell
$env:SPRING_DATASOURCE_URL='jdbc:postgresql://localhost:5433/bd_vyro'
$env:SPRING_DATASOURCE_USERNAME='postgres'
$env:SPRING_DATASOURCE_PASSWORD='12345'
.\mvnw.cmd -Dtest=PostgresIntegracionTest test
```

Este test valida migraciones V1–V6, columnas clave y un flujo real de ficha/pedido/reserva/venta.

### Empaquetado

```bat
mvnw.cmd -DskipTests package
```

## CI

GitHub Actions (`.github/workflows/ci.yml`) ejecuta:

1. **Pruebas H2**: `mvnw clean test`.
2. **PostgreSQL 18 real**: levanta PostgreSQL, aplica baseline, arranca la app con Flyway + `ddl-auto=validate`, verifica versiones/columnas/FK y ejecuta `PostgresIntegracionTest`.

## Estructura relevante

```text
src/main/java/com/vyro/app/
  controller/   # controladores MVC
  service/      # reglas de negocio
  repository/   # acceso a datos JPA
  entity/       # entidades
  config/       # seguridad/configuración
src/main/resources/
  templates/    # vistas Thymeleaf
  db/migration/ # migraciones Flyway
src/test/java/com/vyro/app/
  *Test.java    # pruebas unitarias/integración
```

## Notas operativas

- Los movimientos de stock y flujos críticos usan transacciones y bloqueos de inventario.
- Las reservas separan disponibilidad para pedidos; no descuentan stock físico hasta la entrega/venta correspondiente.
- Los avances de trabajo guardan snapshot de tarifa para evitar repagos al cambiar tarifas.
