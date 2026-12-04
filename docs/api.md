# Referencia de la API

URL base en local: `http://localhost:8080`

Peticiones de ejemplo ejecutables: [`requests.http`](requests.http).

## Convenciones

- Cuerpos y respuestas en **JSON**.
- Todos los endpoints requieren la cabecera `Authorization: Bearer <token>`, **excepto** `POST /api/auth/login` y `POST /api/usuarios`.
- El usuario se identifica por el token. Nunca se envía un `usuarioId` en la URL ni en el body.
- Un recurso que no existe **o que pertenece a otro usuario** devuelve `404`.
- Fechas en formato `yyyy-MM-dd`. Importes con dos decimales.

### Formato de los errores

Errores generales:

```json
{
  "timestamp": "2026-12-04T09:28:24.123",
  "status": 404,
  "mensaje": "Cuenta no encontrada con id: 7"
}
```

Errores de validación (`400`), con el detalle por campo:

```json
{
  "timestamp": "2026-12-04T09:28:24.123",
  "status": 400,
  "errores": {
    "password": "La contraseña debe tener al menos 6 caracteres"
  }
}
```

Sin token, o con token inválido o caducado (`401`):

```json
{ "status": 401, "mensaje": "Autenticación requerida o token inválido" }
```

### Códigos de estado

| Código | Cuándo |
|---|---|
| 200 | Consulta o edición correcta |
| 201 | Recurso creado |
| 204 | Borrado correcto (sin cuerpo) |
| 400 | Datos de entrada inválidos |
| 401 | Falta el token, es inválido o ha caducado; o credenciales incorrectas en el login |
| 404 | El recurso no existe o no es del usuario autenticado |
| 409 | Conflicto: email ya registrado, o borrado de algo con dependencias |
| 500 | Error inesperado |

---

## Autenticación

### `POST /api/auth/login` — público

Cuerpo:

```json
{ "email": "juan@test.com", "password": "123456" }
```

| Respuesta | Descripción |
|---|---|
| `200` | `{ "token": "...", "usuarioId": 1, "nombre": "Juan Pérez" }` |
| `400` | Faltan campos |
| `401` | Email o contraseña incorrectos (mismo mensaje en ambos casos) |

El token caduca a las 24 horas por defecto.

---

## Usuarios

### `POST /api/usuarios` — público (registro)

Cuerpo:

```json
{ "nombre": "Juan Pérez", "email": "juan@test.com", "password": "123456" }
```

Validaciones: nombre obligatorio, email válido y obligatorio, contraseña de al menos 6 caracteres.

| Respuesta | Descripción |
|---|---|
| `201` | `UsuarioResponse` (sin contraseña) |
| `400` | Validación fallida |
| `409` | Ya existe un usuario con ese email |

`UsuarioResponse`:

```json
{ "id": 1, "nombre": "Juan Pérez", "email": "juan@test.com", "fechaCreacion": "2026-12-04T08:52:18.708145" }
```

### `GET /api/usuarios/me`

Devuelve el perfil del usuario autenticado (`200`, `UsuarioResponse`).

### `PUT /api/usuarios/me`

Cuerpo (la contraseña no se cambia por aquí):

```json
{ "nombre": "Juan P.", "email": "juan@test.com" }
```

| Respuesta | Descripción |
|---|---|
| `200` | `UsuarioResponse` actualizado |
| `400` | Validación fallida |
| `409` | El nuevo email ya está en uso |

### `DELETE /api/usuarios/me`

Borra el usuario **y todos sus datos** (transacciones, cuentas y categorías). Responde `204`.

---

## Cuentas

Tipos válidos: `BANCO`, `EFECTIVO`, `TARJETA_CREDITO`, `AHORRO`.

### `GET /api/cuentas`

Lista las cuentas del usuario autenticado (`200`, array de `CuentaResponse`).

### `GET /api/cuentas/{id}`

| Respuesta | Descripción |
|---|---|
| `200` | `CuentaResponse` |
| `404` | No existe o no es tuya |

### `POST /api/cuentas`

Cuerpo:

```json
{ "nombre": "Cuenta BBVA", "tipo": "BANCO", "saldo": 1500.50 }
```

| Respuesta | Descripción |
|---|---|
| `201` | `CuentaResponse` |
| `400` | Nombre vacío, tipo o saldo ausentes, o tipo no válido |

`CuentaResponse`:

```json
{
  "id": 1,
  "nombre": "Cuenta BBVA",
  "tipo": "BANCO",
  "saldo": 1500.50,
  "usuarioId": 1,
  "usuarioNombre": "Juan Pérez"
}
```

### `DELETE /api/cuentas/{id}`

| Respuesta | Descripción |
|---|---|
| `204` | Borrada |
| `404` | No existe o no es tuya |
| `409` | La cuenta tiene transacciones asociadas |

---

## Categorías

Tipos válidos: `INGRESO`, `GASTO`.

### `GET /api/categorias`

Lista las categorías del usuario autenticado (`200`, array de `CategoriaResponse`).

### `POST /api/categorias`

Cuerpo (`icono` es opcional):

```json
{ "nombre": "Comida", "tipo": "GASTO", "icono": "🍔" }
```

| Respuesta | Descripción |
|---|---|
| `201` | `CategoriaResponse` |
| `400` | Nombre vacío, o tipo ausente o no válido |

`CategoriaResponse`:

```json
{ "id": 1, "nombre": "Comida", "tipo": "GASTO", "icono": "🍔", "usuarioId": 1 }
```

### `DELETE /api/categorias/{id}`

| Respuesta | Descripción |
|---|---|
| `204` | Borrada |
| `404` | No existe o no es tuya |
| `409` | La categoría tiene transacciones asociadas |

---

## Transacciones

El tipo del movimiento (ingreso o gasto) **lo determina la categoría**. El `monto` se envía siempre en positivo.

### `GET /api/transacciones`

Lista las transacciones del usuario, de la más reciente a la más antigua (`200`, array de `TransaccionResponse`). Aún sin filtros ni paginación.

### `POST /api/transacciones`

Cuerpo (`descripcion` es opcional):

```json
{
  "descripcion": "Compra semanal",
  "monto": 50.00,
  "fecha": "2026-12-04",
  "cuentaId": 1,
  "categoriaId": 1
}
```

Validaciones: `monto` obligatorio y mayor o igual a 0.01; `fecha`, `cuentaId` y `categoriaId` obligatorios.

Efecto: si la categoría es `GASTO`, el saldo de la cuenta baja en `monto`; si es `INGRESO`, sube.

| Respuesta | Descripción |
|---|---|
| `201` | `TransaccionResponse` |
| `400` | Validación fallida |
| `404` | La cuenta o la categoría no existen o no son tuyas |

`TransaccionResponse`:

```json
{
  "id": 1,
  "descripcion": "Compra semanal",
  "monto": 50.00,
  "fecha": "2026-12-04",
  "tipo": "GASTO",
  "cuentaId": 1,
  "cuentaNombre": "Cuenta BBVA",
  "categoriaId": 1,
  "categoriaNombre": "Comida"
}
```

### `DELETE /api/transacciones/{id}`

Borra la transacción y **revierte su efecto en el saldo** de la cuenta.

| Respuesta | Descripción |
|---|---|
| `204` | Borrada |
| `404` | No existe o no es tuya |

---

## Pendiente (MVP)

Editar cuentas, categorías y transacciones; filtros y paginación en `GET /api/transacciones`; resumen mensual y gasto por categoría; cambio de contraseña. Ver las [issues](../../../issues) del repositorio.