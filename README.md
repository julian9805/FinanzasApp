# Finanzas App — Backend

API REST para el control de finanzas personales. Cada usuario gestiona sus propias **cuentas**, **categorías** y **transacciones**, y el saldo de cada cuenta se mantiene actualizado automáticamente al registrar o borrar movimientos.

> **Estado:** en desarrollo, camino al MVP. Lo completado y lo pendiente está en las [issues](../../issues) y los [milestones](../../milestones) del repositorio.

El frontend vive en otro repositorio: [FinanzasAppFront](https://github.com/julian9805/FinanzasAppFront).

## Qué hace hoy

- Registro de usuarios y autenticación con **JWT**; contraseñas guardadas con **BCrypt**.
- Gestión de **cuentas** (banco, efectivo, tarjeta de crédito, ahorro).
- Gestión de **categorías** de ingreso y de gasto, propias de cada usuario.
- **Transacciones** que actualizan el saldo de la cuenta dentro de una transacción de base de datos (o se aplica todo, o nada).
- **Aislamiento total entre usuarios**: nadie puede ver ni modificar datos ajenos.
- Errores en JSON con un formato coherente y códigos HTTP correctos.
- Borrado seguro: no se puede borrar una cuenta o categoría con transacciones asociadas.

## Stack

| Pieza | Tecnología |
|---|---|
| Lenguaje | Java 17 |
| Framework | Spring Boot (Web, Data JPA, Validation, Security) |
| Base de datos | PostgreSQL 16 (en Docker) |
| Autenticación | JWT con la librería jjwt |
| Utilidades | Lombok, Maven (con wrapper incluido) |

## Requisitos

- JDK 17
- Docker Desktop (para PostgreSQL)
- No hace falta instalar Maven: el proyecto incluye `mvnw`.

> Si tienes varios JDK instalados (por ejemplo el 17 y el 25), asegúrate de que la terminal usa el 17: `java -version`.

## Arranque rápido

1. **Levanta la base de datos** (con Docker Desktop abierto):

   ```bash
   docker compose up -d
   docker ps
   ```

   Debe aparecer el contenedor `finanzas-db` con estado `Up`.

2. **Arranca la aplicación**:

   ```bash
   # Windows (PowerShell)
   .\mvnw spring-boot:run

   # Linux / macOS
   ./mvnw spring-boot:run
   ```

   También puedes ejecutar `FinanzasAppApplication` desde IntelliJ con el botón Run.

3. La API queda disponible en `http://localhost:8080`. Cuando veas `Started FinanzasAppApplication` en la consola, está lista.

Para parar la base de datos conservando los datos: `docker compose down`. Para borrarlos también: `docker compose down -v`.

## Configuración

La configuración está en `src/main/resources/application.yml`. Los valores sensibles se leen de variables de entorno, con un valor por defecto **solo válido para desarrollo local**:

| Variable | Para qué sirve | Valor por defecto (solo desarrollo) |
|---|---|---|
| `DB_USERNAME` | Usuario de PostgreSQL | `finanzas_user` |
| `DB_PASSWORD` | Contraseña de PostgreSQL | `finanzas_pass` |
| `JWT_SECRET` | Clave con la que se firman los tokens (mínimo 32 caracteres) | clave de desarrollo |

La caducidad del token se configura en `app.jwt.expiration-ms` (por defecto, 24 horas).

> ⚠️ **En cualquier entorno que no sea tu ordenador**, define estas variables con valores propios. Quien conozca el secreto JWT puede fabricar tokens válidos. Los archivos `.env` están en el `.gitignore`.

## Probar la API

El archivo [`docs/requests.http`](docs/requests.http) contiene peticiones listas para ejecutar desde el cliente HTTP de IntelliJ. El flujo básico:

```http
### 1. Registrarse
POST http://localhost:8080/api/usuarios
Content-Type: application/json

{ "nombre": "Juan Pérez", "email": "juan@test.com", "password": "123456" }

### 2. Iniciar sesión (devuelve el token)
POST http://localhost:8080/api/auth/login
Content-Type: application/json

{ "email": "juan@test.com", "password": "123456" }

### 3. Usar el token en el resto de peticiones
GET http://localhost:8080/api/cuentas
Authorization: Bearer <token>
```

Los tokens caducan; si empiezas a recibir `401`, vuelve a iniciar sesión.

## Resumen de endpoints

Todos requieren cabecera `Authorization: Bearer <token>` salvo los marcados como públicos. El usuario se identifica **siempre por el token**, nunca por un id en la URL o el body.

| Método | Ruta | Descripción |
|---|---|---|
| POST | `/api/auth/login` | Iniciar sesión (público) |
| POST | `/api/usuarios` | Registrarse (público) |
| GET / PUT / DELETE | `/api/usuarios/me` | Ver, editar o borrar mi usuario |
| GET / POST | `/api/cuentas` | Listar mis cuentas / crear una |
| GET / DELETE | `/api/cuentas/{id}` | Consultar / borrar una cuenta |
| GET / POST | `/api/categorias` | Listar mis categorías / crear una |
| DELETE | `/api/categorias/{id}` | Borrar una categoría |
| GET / POST | `/api/transacciones` | Listar mis transacciones / registrar una |
| DELETE | `/api/transacciones/{id}` | Borrar una transacción (revierte el saldo) |

El detalle de cada endpoint (cuerpos, respuestas y errores) está en [docs/api.md](docs/api.md).

## Estructura del proyecto

```
src/main/java/com/julian/finanzasapp/
├── account/        Cuentas (entidad, repositorio, servicio, controlador, DTOs)
├── auth/           Login y DTOs de autenticación
├── category/       Categorías
├── transaction/    Transacciones y actualización de saldo
├── user/           Usuarios y perfil
├── security/       JwtService y filtro de autenticación
├── config/         Seguridad (SecurityConfig) y codificador de contraseñas
└── exception/      Excepciones propias y manejador global de errores
```

Cada funcionalidad sigue la misma estructura en capas: `Controller → Service → Repository`, con DTOs de entrada y salida.

## Documentación

- [Arquitectura y modelo de datos](docs/arquitectura.md)
- [Referencia de la API](docs/api.md)
- [Decisiones de diseño](docs/decisiones.md)

## Hoja de ruta

Para llegar al MVP faltan, entre otras cosas: editar cuentas, categorías y transacciones; filtros y paginación de transacciones; resumen mensual; configuración de CORS para el frontend; cambio de contraseña; Swagger/OpenAPI; tests; y empaquetar la aplicación con Docker. El seguimiento completo está en las [issues](../../issues).

## Limitaciones conocidas

- Aún no hay endpoints para **editar** cuentas, categorías ni transacciones.
- El listado de transacciones no tiene filtros ni paginación.
- Las tablas se crean con `ddl-auto: update`, pensado para desarrollo; se migrará a Flyway.
- Un token sigue siendo válido hasta que caduca, incluso si el usuario ha sido borrado.