# VYRO

Sistema de gestión para taller y comercialización de calzado. Incluye ventas, pedidos, cobranzas, inventario, producción, compras, personal, reportes y un asistente de consultas en lenguaje natural.

## Stack

- Java 21
- Spring Boot 4.2.0
- Spring MVC + Thymeleaf
- Spring Security
- Spring Data JPA / Hibernate
- PostgreSQL
- Bootstrap 5 y Bootstrap Icons

## Requisitos

- JDK 21 o superior
- Maven Wrapper incluido (`mvnw` / `mvnw.cmd`)
- PostgreSQL 14 o superior

## Inicio rápido (desarrollo)

La configuración de desarrollo usa por defecto:

- Base de datos: `bd_vyro`
- Host/puerto: `localhost:5433`
- Usuario: `postgres`
- Contraseña: `12345`
- Admin inicial: `admin` / `admin123`

Si tu PostgreSQL usa otro puerto o credenciales, define `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` y `SPRING_DATASOURCE_PASSWORD`.

### 1. Crear la base y restaurar el dump

```bash
createdb -h localhost -p 5433 -U postgres bd_vyro
psql -h localhost -p 5433 -U postgres -d bd_vyro -f db_vyro.sql
```

El dump incluido tiene el hash del administrador sanitizado. Al arrancar, `AdminInitializer` lo reemplaza usando `ADMIN_PASSWORD` (en desarrollo, `admin123`).

#### Restaurar desde pgAdmin

1. Registra el servidor en pgAdmin con estos datos:
   - Host: `localhost`
   - Puerto: `5433`
   - Usuario: `postgres`
   - Contraseña: `12345`
2. Crea una base de datos vacía llamada `bd_vyro`.
3. Haz clic derecho sobre `bd_vyro` → **Restore...**
4. Selecciona el archivo `db_vyro.backup`.
5. Deja el formato en **Custom or tar** y ejecuta la restauración.
6. Si pgAdmin muestra errores porque la base no está vacía, crea otra base y restaura sobre ella.

También puedes usar `db_vyro.sql` desde la terminal con `psql`; ese formato no es el más adecuado para el diálogo **Restore** de pgAdmin.

### 2. Ejecutar

Windows:

```bat
mvnw.cmd spring-boot:run
```

Linux/macOS:

```bash
./mvnw spring-boot:run
```

Abrir `http://localhost:8080` e iniciar sesión con `admin` / `admin123`.

### 3. Compilar y probar

```bash
mvnw.cmd clean package
mvnw.cmd test
```

Las pruebas levantan el contexto de Spring y requieren que la base de desarrollo esté disponible.

## Perfiles

### `dev` (por defecto)

- Base local `bd_vyro` en el puerto `5433`.
- SQL visible en consola.
- Plantillas sin caché.
- Contraseña de administrador de conveniencia: `admin123`.

### `prod`

No tiene valores por defecto para credenciales. Es obligatorio definir:

| Variable | Obligatoria | Descripción |
|---|---:|---|
| `SPRING_PROFILES_ACTIVE` | Sí | Debe ser `prod`. |
| `SPRING_DATASOURCE_URL` | Sí | URL JDBC de PostgreSQL. |
| `SPRING_DATASOURCE_USERNAME` | Sí | Usuario de la base. |
| `SPRING_DATASOURCE_PASSWORD` | Sí | Contraseña de la base. |
| `ADMIN_PASSWORD` | Sí | Contraseña del administrador inicial o para rotar el hash por defecto. |
| `ADMIN_USERNAME` | No | Por defecto `admin`. |
| `ADMIN_EMAIL` | No | Por defecto `admin@vyro.local`. |
| `SESSION_COOKIE_SECURE` | No | Por defecto `true`; usar `false` solo en pruebas HTTP locales. |
| `PORT` | No | Puerto del servidor; por defecto `8080`. |

Ejemplo:

```bash
export SPRING_PROFILES_ACTIVE=prod
export SPRING_DATASOURCE_URL='jdbc:postgresql://host:5432/bd_vyro'
export SPRING_DATASOURCE_USERNAME='vyro'
export SPRING_DATASOURCE_PASSWORD='clave-segura'
export ADMIN_PASSWORD='clave-admin-segura'
java -jar target/vyro-0.0.1-SNAPSHOT.jar
```

En PowerShell:

```powershell
$env:SPRING_PROFILES_ACTIVE="prod"
$env:SPRING_DATASOURCE_URL="jdbc:postgresql://host:5432/bd_vyro"
$env:SPRING_DATASOURCE_USERNAME="vyro"
$env:SPRING_DATASOURCE_PASSWORD="clave-segura"
$env:ADMIN_PASSWORD="clave-admin-segura"
java -jar target\vyro-0.0.1-SNAPSHOT.jar
```

## Docker

```bash
docker build -t vyro .
docker run --rm -p 8080:8080 \
  -e SPRING_PROFILES_ACTIVE=prod \
  -e SPRING_DATASOURCE_URL='jdbc:postgresql://host:5432/bd_vyro' \
  -e SPRING_DATASOURCE_USERNAME='vyro' \
  -e SPRING_DATASOURCE_PASSWORD='clave-segura' \
  -e ADMIN_PASSWORD='clave-admin-segura' \
  vyro
```

La imagen:

- Compila con Java 21.
- Ejecuta con un usuario no root (`vyro`).
- Usa el perfil `prod`.
- Incluye un `HEALTHCHECK` TCP.
- Crea `/app/uploads` con permisos de escritura. Si montas un volumen, asegúrate de que el usuario `vyro` pueda escribir en él.

En Render, configura las variables de entorno y usa el puerto que entrega `PORT`.

## Base de datos

- La base recomendada para esta versión es `bd_vyro`.
- El dump `db_vyro.sql` contiene el esquema y datos de ejemplo/operativos.
- Si vienes de una versión anterior, puedes respaldar esa base con `pg_dump`, restaurarla como `bd_vyro` y apuntar `SPRING_DATASOURCE_URL` a la nueva base.
- El dump está excluido de Git mediante `db_*.sql` porque puede contener datos reales. No lo publiques en repositorios públicos.

## Administrador inicial

`AdminInitializer`:

- Crea el usuario administrador si no existe y `ADMIN_PASSWORD` está definido.
- Si el hash guardado es inválido (por ejemplo, el marcador `CHANGE_ME_ADMIN_PASSWORD` del dump), lo reemplaza con `ADMIN_PASSWORD`.
- Si detecta la contraseña de desarrollo `admin123`, la rota cuando se define una `ADMIN_PASSWORD` distinta.
- En `prod`, falla al arrancar si no existe el administrador y no se definió `ADMIN_PASSWORD`, si el hash guardado es inválido o si `ADMIN_PASSWORD` es `admin123`.

## Seguridad

- No hay contraseñas de producción dentro del proyecto.
- El perfil `dev` conserva credenciales locales de conveniencia; no lo uses en producción.
- En producción se recomienda HTTPS, `SESSION_COOKIE_SECURE=true` y una contraseña de administrador robusta.
- Los recursos `/img/**`, `/css/**`, `/js/**` y `/favicon.ico` son públicos para permitir el login y la interfaz.
- `/uploads/**` se mantiene público para mostrar imágenes de productos. Valida siempre el tipo y tamaño de los archivos subidos.
- `spring.jpa.open-in-view` está deshabilitado (`false`). Las pantallas se validaron con un smoke test; para nuevas relaciones LAZY usa fetch joins o DTOs.

## Marca

Los recursos de marca están en `src/main/resources/static/img`:

- `vyro-logo-horizontal-white.png`: sidebar y login.
- `vyro-logo-horizontal-dark.png`: comprobantes imprimibles.
- `vyro-logo-white.png` / `vyro-logo-dark.png`: versión vertical.
- `vyro-mark-white.png` / `vyro-mark-dark.png`: isotipo.
- `vyro-favicon.png` y `vyro-apple-touch-icon.png`: iconos del navegador.

## Estructura

```text
src/main/java/com/vyro/app
  config/       Seguridad, auditoría, configuración web y admin inicial
  controller/   Controladores MVC
  entity/       Entidades JPA
  repository/   Repositorios Spring Data
  service/      Lógica de negocio
src/main/resources
  templates/    Vistas Thymeleaf
  static/       CSS, JS e imágenes
  application*.properties
db_vyro.sql     Dump de PostgreSQL
Dockerfile
```
