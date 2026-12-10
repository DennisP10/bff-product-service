# Flujo de escrituras: crear, actualizar y eliminar en los dos

> Fuente: enunciado oficial, sección 3.1. Lo hace `aplicacion/EscrituraDeProductos` usando el puerto `ServicioDeNegocioProductos` dos veces: una para el principal y otra para la réplica.
> Cada llamada a un servicio de negocio ya trae timeout y reintentos (ver `resiliencia.md`). "Falla" en este documento significa **después** de los 3 intentos.

## 1. Reglas comunes

1. **Validar el cuerpo primero.** Si no cumple `dominio-producto.md` ⇒ **400** sin llamar a ningún servicio de negocio. Log: `Validación fallida: <mensaje>. No se llamó a ningún servicio de negocio`.
2. **Principal primero.** Si el principal falla ⇒ **503** y **no** se llama a la réplica.
3. **Error de cliente del principal (400 o 404)** ⇒ el BFF devuelve ese mismo código y **no** llama a la réplica.
4. **Réplica después,** solo si el principal respondió bien.
5. **Si la réplica falla ⇒ deshacer en el principal y 503** con `message` `No se pudo replicar el producto; la operación se revirtió`.
6. **Si el deshacer también falla** ⇒ log de nivel `ERROR` con el id y el texto `INCONSISTENCIA`, y **503**.
7. **Nunca** responder 201 / 200 / 204 si la réplica falló.

Formato del log de inconsistencia (**propuesta**, lo obligatorio es el id y la palabra):

```
ERROR INCONSISTENCIA producto id=<uuid> operacion=<CREAR|ACTUALIZAR|ELIMINAR>: no se pudo deshacer en el principal tras fallar la réplica
```

### ¿Qué cuenta como "falla de la réplica"?

| Respuesta de la réplica | Tratamiento |
|---|---|
| Timeout, conexión rechazada o 5xx tras 3 intentos | Falla ⇒ deshacer |
| 4xx (400, 404 en PUT, 409) | Falla ⇒ deshacer, sin reintentar **(interpretación: el enunciado no lo dice; si la réplica rechaza lo que el principal aceptó, las bases quedarían distintas)** |
| 404 en DELETE | **Éxito** **(interpretación: el producto ya no está en la réplica, que es el estado buscado; además puede ser el segundo intento de un DELETE que sí se aplicó)** |

## 2. Crear — `POST /api/products`

| Paso | Acción | Resultado |
|---|---|---|
| 1 | Validar el cuerpo | Inválido ⇒ **400**, fin |
| 2 | Generar `ProductoId` nuevo (UUID) | — |
| 3 | `POST /products` al principal con el id | 201 o 200 ⇒ seguir · 400 ⇒ **400**, fin · 409 ⇒ **503**, fin · falla ⇒ **503**, fin |
| 4 | `POST /products` a la réplica con el **mismo** id | 201 o 200 ⇒ **201** al cliente con `Location: /api/products/{id}` · falla ⇒ paso 5 |
| 5 | Deshacer: `DELETE /products/{id}` en el principal | 204 o 404 ⇒ **503** · falla ⇒ log `INCONSISTENCIA` y **503** |

- Antes de escribir no se guarda nada.
- 200 del servicio de negocio en el POST significa "ya existía igual" (un reintento que sí se guardó): es éxito.
- Un 409 del principal no debería pasar con un UUID nuevo. Si pasa, se responde **503** con log de error y no se llama a la réplica: el contrato 4.1 de POST solo admite 201, 400 o 503, así que el BFF nunca devuelve 409.

## 3. Actualizar — `PUT /api/products/{id}`

| Paso | Acción | Resultado |
|---|---|---|
| 1 | Validar el cuerpo y el id del path | Cuerpo inválido ⇒ **400** · id no UUID ⇒ **404**, fin |
| 2 | Leer el producto actual del principal con `consultarEstadoActual` (reintentos, **sin** circuit breaker) y **guardarlo** (valores anteriores) | No existe ⇒ **404**, fin · falla ⇒ **503**, fin |
| 3 | `PUT /products/{id}` al principal con los nuevos valores | 200 ⇒ seguir · 400 / 404 ⇒ ese código, fin · falla ⇒ **503**, fin |
| 4 | `PUT /products/{id}` a la réplica con los nuevos valores | 200 ⇒ **200** con el producto actualizado · falla ⇒ paso 5 |
| 5 | Deshacer: `PUT /products/{id}` en el principal con los **valores anteriores** | 200 ⇒ **503** · falla ⇒ log `INCONSISTENCIA` y **503** |

## 4. Eliminar — `DELETE /api/products/{id}`

| Paso | Acción | Resultado |
|---|---|---|
| 1 | Validar el id del path | id no UUID ⇒ **404**, fin |
| 2 | Leer el producto actual del principal con `consultarEstadoActual` (reintentos, **sin** circuit breaker) y **guardarlo** | No existe ⇒ **404**, fin · falla ⇒ **503**, fin |
| 3 | `DELETE /products/{id}` en el principal | 204 ⇒ seguir · 404 ⇒ seguir **(interpretación: ya se comprobó que existía en el paso 2; un 404 aquí es el reintento de un DELETE que sí se aplicó)** · falla ⇒ **503**, fin |
| 4 | `DELETE /products/{id}` en la réplica | 204 o 404 ⇒ **204** sin cuerpo · falla ⇒ paso 5 |
| 5 | Deshacer: `POST /products` en el principal con el **mismo id y los mismos valores** guardados | 201 o 200 ⇒ **503** · falla ⇒ log `INCONSISTENCIA` y **503** |

El deshacer del DELETE es un POST: por eso la creación idempotente de BL (201 / 200 / 409) es importante también aquí.

## 5. Cómo se escribe en código (guía, no implementación)

- Un método por operación en `EscrituraDeProductos`: `crear`, `actualizar`, `eliminar`.
- El paso "réplica + deshacer" tiene la misma forma en las tres operaciones: intentar la réplica, si falla ejecutar el deshacer, si el deshacer falla registrar la inconsistencia, y siempre terminar en 503. Al tener **tres** casos (Rule of Three), es razonable extraerlo a un método privado que reciba "qué hacer en la réplica" y "cómo deshacer". Si el equipo prefiere dejarlo explícito en cada método por claridad, también es válido.
- Los `try/catch` de este flujo están en `excepciones.md`, sección 4.
- No hay `@Transactional`: el BFF no tiene base de datos. El "deshacer" es la compensación manual que exige el enunciado.

## 6. Diagrama que corresponde

`docs/secuencias.drawio`, página "Secuencia 1 — crear con falla de la réplica":

```
Cliente → BFF: POST /api/products
BFF → Principal: POST /products            ← 201
BFF → Réplica: POST /products (intento 1)   ✕ conexión rechazada
         (espera 500 ms)
BFF → Réplica: POST /products (intento 2)   ✕
         (espera 500 ms)
BFF → Réplica: POST /products (intento 3)   ✕
BFF → Principal: DELETE /products/{id}      ← 204   (deshacer)
BFF → Cliente                               ← 503
```

Cada flecha de respuesta lleva su código HTTP.
