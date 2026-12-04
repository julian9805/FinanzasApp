# Decisiones de diseño

Registro de las decisiones técnicas más importantes del proyecto y el motivo de cada una. Sirve para recordar el *porqué* cuando se retome el código y para justificar el diseño ante quien lo revise.

---

## 1. DTOs en lugar de exponer las entidades

**Decisión:** los controllers reciben `*Request` y devuelven `*Response`. Las entidades JPA nunca salen por la API.

**Por qué:**
- Evita filtrar campos internos. Al principio `Usuario` se devolvía tal cual y la respuesta incluía el hash de la contraseña; con DTOs eso es imposible.
- El cliente envía lo mínimo (por ejemplo, el `Request` de cuenta no lleva `id`).
- Evita referencias circulares al serializar (`Usuario → Cuenta → Usuario`).

**Coste:** más clases y un método de conversión en cada servicio.

## 2. `BigDecimal` para el dinero

**Decisión:** todos los importes son `BigDecimal` (columna `numeric(15,2)`), operados con `add` y `subtract`.

**Por qué:** `double` y `float` tienen errores de redondeo (`0.1 + 0.2 = 0.30000000000000004`). En una aplicación financiera eso no es aceptable.

## 3. Enums guardados como texto

**Decisión:** `@Enumerated(EnumType.STRING)` para `TipoCuenta` y `TipoCategoria`.

**Por qué:** con el modo numérico (`ORDINAL`), añadir un valor en medio del enum cambiaría el significado de los datos ya guardados. Con texto es legible y seguro.

## 4. Relaciones `LAZY`

**Decisión:** las relaciones `@ManyToOne` usan `FetchType.LAZY`.

**Por qué:** por defecto Hibernate carga siempre el objeto relacionado. Con `LAZY` solo se carga cuando se necesita, lo que evita consultas innecesarias.

## 5. El tipo del movimiento sale de la categoría

**Decisión:** la transacción no tiene campo `tipo`. El `monto` es siempre positivo y el signo lo decide `categoria.tipo` (`INGRESO` suma, `GASTO` resta).

**Por qué:** si el cliente pudiera enviar el tipo por separado, podría mandar un `INGRESO` con una categoría de `GASTO`. Con una única fuente de verdad no hay datos contradictorios posibles.

## 6. El saldo se actualiza dentro de una transacción de base de datos

**Decisión:** crear y borrar transacciones son métodos `@Transactional`, que guardan el movimiento y modifican el saldo de la cuenta a la vez.

**Por qué:** si una escritura funcionara y la otra no, el saldo quedaría descuadrado. Con `@Transactional`, ante cualquier error se deshace todo.

## 7. La transacción no guarda el usuario

**Decisión:** el usuario dueño de una transacción se obtiene a través de su cuenta.

**Por qué:** guardarlo también en la transacción duplicaría el dato y permitiría inconsistencias (una transacción de un usuario sobre la cuenta de otro).

## 8. El usuario sale del token, nunca del cliente

**Decisión:** ningún endpoint recibe un `usuarioId`. Los controllers lo obtienen del token con `@AuthenticationPrincipal`, y las consultas se filtran por él (`findByIdAndUsuarioId`).

**Por qué:** si el id viniera en la URL o el body, cualquier usuario autenticado podría consultar o modificar datos ajenos cambiando un número. De este modo, acceder a datos de otro usuario no es posible, y no hay que comprobar permisos en cada método.

## 9. `404` y no `403` para recursos ajenos

**Decisión:** pedir un recurso que existe pero es de otro usuario devuelve `404`, igual que si no existiera.

**Por qué:** un `403` confirmaría que ese id existe. Con `404` no se revela nada sobre datos de otros usuarios.

## 10. JWT sin estado

**Decisión:** autenticación con JWT firmado, sin sesiones en el servidor (`STATELESS`) y con CSRF desactivado. El token solo contiene el id y el email.

**Por qué:**
- No hay que guardar ni sincronizar sesiones; cualquier instancia puede validar el token.
- CSRF protege a las aplicaciones que usan cookies de sesión; con un token en una cabecera no aplica.
- Un JWT va firmado, pero **no cifrado**, así que no debe llevar datos sensibles.

**Coste conocido:** un token sigue siendo válido hasta que caduca, aunque el usuario se haya borrado. Pendiente de resolver (ver issues).

## 11. Mismo error de login para email inexistente y contraseña errónea

**Decisión:** en ambos casos se devuelve `401` con el mismo mensaje.

**Por qué:** si fueran distintos, un atacante podría averiguar qué emails están registrados.

## 12. Contraseñas con BCrypt

**Decisión:** las contraseñas se guardan como hash BCrypt; nunca en texto plano. Para comprobar una contraseña se usa `PasswordEncoder.matches`.

**Por qué:** BCrypt es de una sola vía y lleva sal incorporada: ni con acceso a la base de datos se pueden recuperar las contraseñas originales.

## 13. Reglas de borrado

**Decisión:**
- Borrar una **cuenta** o **categoría** con transacciones: `409` con un mensaje claro.
- Borrar el **usuario**: se borra todo lo suyo en cascada.

**Por qué:** borrar una cuenta y arrastrar en silencio todo su historial financiero sería peligroso, así que se obliga a decidir antes qué hacer con las transacciones. Borrar el propio usuario, en cambio, expresa la intención de eliminar todos sus datos. Como red de seguridad, cualquier `DataIntegrityViolationException` no prevista devuelve `409` en lugar de `500`.

## 14. Credenciales fuera del código

**Decisión:** usuario y contraseña de la base de datos y el secreto JWT se leen de variables de entorno (`${DB_USERNAME:...}`), con valores por defecto solo válidos para desarrollo local. `.env` está en el `.gitignore`.

**Por qué:** el repositorio es público o puede llegar a serlo. Cada entorno debe tener sus propias credenciales.

**Pendiente:** hacer obligatorio el secreto JWT en producción mediante perfiles (ver issues).

## 15. Estructura por funcionalidad

**Decisión:** un paquete por concepto de negocio (`account`, `category`, `transaction`, `user`), cada uno con su controller, service, repository, entidad y DTOs.

**Por qué:** todo lo relacionado con una funcionalidad está junto, y es más fácil de encontrar y de extraer si el proyecto crece.

## 16. Esquema generado por Hibernate (temporal)

**Decisión:** `ddl-auto: update` mientras se desarrolla.

**Por qué:** es cómodo para iterar rápido sobre el modelo.

**Limitación:** no es válido para producción, porque no versiona los cambios de la base de datos. Está previsto migrar a **Flyway**.