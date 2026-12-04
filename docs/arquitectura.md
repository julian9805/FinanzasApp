# Arquitectura

## Visión general

Aplicación monolítica en capas, organizada **por funcionalidad** (un paquete por concepto: `user`, `account`, `category`, `transaction`), con paquetes transversales para seguridad, configuración y errores.

```mermaid
flowchart LR
    C[Cliente] --> F[JwtAuthenticationFilter]
    F --> CT[Controller]
    CT --> S[Service]
    S --> R[Repository]
    R --> DB[(PostgreSQL)]
```

| Capa | Responsabilidad |
|---|---|
| **Filtro JWT** | Lee el token de la cabecera `Authorization`, lo valida y deja el id del usuario como autenticado. |
| **Controller** | Expone los endpoints REST, valida la entrada (`@Valid`) y recibe el id del usuario desde el token. No contiene lógica de negocio. |
| **Service** | Lógica de negocio: reglas, comprobación de propiedad de los datos, actualización de saldos, transacciones de base de datos. |
| **Repository** | Acceso a datos con Spring Data JPA. Las consultas se generan a partir del nombre de los métodos. |
| **DTOs** | Objetos de entrada (`*Request`) y salida (`*Response`). Las entidades JPA nunca se exponen directamente. |
| **GlobalExceptionHandler** | Convierte las excepciones en respuestas JSON con el código HTTP adecuado. |

## Paquetes

```
com.julian.finanzasapp
├── account       Cuenta, TipoCuenta, CuentaRepository, CuentaService, CuentaController, dto/
├── auth          AuthService, AuthController, dto/
├── category      Categoria, TipoCategoria, CategoriaRepository, CategoriaService, CategoriaController, dto/
├── transaction   Transaccion, TransaccionRepository, TransaccionService, TransaccionController, dto/
├── user          Usuario, UsuarioRepository, UsuarioService, UsuarioController, dto/
├── security      JwtService, JwtAuthenticationFilter
├── config        SecurityConfig, PasswordConfig
└── exception     RecursoNoEncontradoException, RecursoDuplicadoException,
                  CredencialesInvalidasException, OperacionNoPermitidaException,
                  GlobalExceptionHandler
```

## Modelo de datos

```mermaid
erDiagram
    USUARIOS ||--o{ CUENTAS : tiene
    USUARIOS ||--o{ CATEGORIAS : define
    CUENTAS ||--o{ TRANSACCIONES : registra
    CATEGORIAS ||--o{ TRANSACCIONES : clasifica

    USUARIOS {
        bigint id PK
        varchar nombre
        varchar email UK
        varchar password "hash BCrypt"
        timestamp fecha_creacion
    }
    CUENTAS {
        bigint id PK
        varchar nombre
        varchar tipo "BANCO, EFECTIVO, TARJETA_CREDITO, AHORRO"
        numeric saldo "precision 15, escala 2"
        bigint usuario_id FK
    }
    CATEGORIAS {
        bigint id PK
        varchar nombre
        varchar tipo "INGRESO, GASTO"
        varchar icono
        bigint usuario_id FK
    }
    TRANSACCIONES {
        bigint id PK
        varchar descripcion
        numeric monto "siempre positivo"
        date fecha
        bigint cuenta_id FK
        bigint categoria_id FK
    }
```

Puntos a tener en cuenta:

- **Una transacción no guarda el usuario**: se llega a él a través de su cuenta (`transaccion → cuenta → usuario`). Así no hay información duplicada que pueda quedar inconsistente.
- **El tipo del movimiento (ingreso o gasto) sale de la categoría.** El `monto` es siempre positivo; el signo lo decide `categoria.tipo`.
- Las relaciones `@ManyToOne` son `LAZY`.

## Autenticación y autorización

```mermaid
sequenceDiagram
    participant C as Cliente
    participant F as Filtro JWT
    participant A as Controller y Service
    participant DB as PostgreSQL

    C->>A: POST /api/auth/login (email, password)
    A->>DB: Busca el usuario por email
    A->>A: Compara la contraseña con el hash BCrypt
    A-->>C: 200 con el token JWT

    C->>F: GET /api/cuentas (Authorization: Bearer token)
    F->>F: Valida firma y caducidad
    F->>A: Petición autenticada (principal = id del usuario)
    A->>DB: Consulta solo los datos de ese usuario
    A-->>C: 200 con los datos
```

- El token es **JWT firmado (HMAC)**; contiene el id del usuario (`subject`), su email y la caducidad. Está firmado pero **no cifrado**: no debe incluir nada sensible.
- La aplicación es **sin estado** (`STATELESS`): no se guardan sesiones en el servidor. CSRF está desactivado porque no se usan cookies de sesión.
- **Rutas públicas:** `POST /api/auth/**` y `POST /api/usuarios` (registro). Todo lo demás requiere token válido. Sin token o con token inválido, la respuesta es `401` en JSON.
- **Autorización por propiedad:** los controllers reciben el id del usuario con `@AuthenticationPrincipal` y los services solo buscan datos que le pertenezcan (`findByIdAndUsuarioId`, `findByUsuarioId`...). Un recurso de otro usuario se comporta como si no existiera (`404`).

## Consistencia de saldos

Crear o borrar una transacción modifica también el saldo de la cuenta. Esas dos escrituras ocurren dentro de un método `@Transactional`:

- **Crear:** `INGRESO` suma el monto al saldo; `GASTO` lo resta.
- **Borrar:** se aplica el efecto contrario, de modo que la cuenta recupera su saldo anterior.
- Si algo falla a mitad, se deshace todo (*rollback*).

Los importes se manejan con `BigDecimal` (`add` / `subtract`), nunca con `double`.

## Reglas de borrado

| Qué se borra | Comportamiento |
|---|---|
| Transacción | Se borra y se revierte su efecto en el saldo. |
| Cuenta con transacciones | **Rechazado** con `409`. |
| Categoría con transacciones | **Rechazado** con `409`. |
| Cuenta o categoría sin transacciones | Se borra. |
| Usuario (`DELETE /api/usuarios/me`) | Se borra **en cascada**: transacciones, cuentas, categorías y, por último, el usuario. |

Como red de seguridad, cualquier `DataIntegrityViolationException` no prevista también devuelve `409`.

## Base de datos

- PostgreSQL 16, levantado con `docker-compose.yml` (contenedor `finanzas-db`, volumen `finanzas_data`).
- Las tablas se generan con `spring.jpa.hibernate.ddl-auto: update`, adecuado solo para desarrollo. Está previsto migrar a Flyway.