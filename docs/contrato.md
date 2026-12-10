# Contrato de respuestas (idéntico en los tres repos)

> **Fuente de verdad:** enunciado oficial "Catálogo de productos resiliente: BFF con réplica, reintentos y circuit breaker", sección 4.
> Este archivo es **el mismo** en `bff-product-service`, `bl-product-service` y `bl-product-service-replicate`. Si se cambia en uno, se copia a los otros dos en el mismo commit lógico.
> Las filas marcadas con **(interpretación)** no están literalmente en el enunciado: son decisiones del equipo para cubrir un hueco. Se pueden cambiar, pero en los tres repos a la vez.

## 1. Servicios y puertos

| Servicio | Puerto | Ruta base | Base de datos |
|---|---|---|---|
| `bff-product-service` | 8080 | `/api/products` | Ninguna |
| `bl-product-service` (principal) | 8081 | `/products` | H2 archivo propia |
| `bl-product-service-replicate` (réplica) | 8082 | `/products` | H2 archivo propia, independiente |

El cliente (Postman / curl) **solo** habla con el BFF. Los servicios de negocio solo reciben llamadas del BFF.

## 2. BFF: `/api/products`

### POST `/api/products`

| Caso | HTTP | Cuerpo | Cabeceras |
|---|---|---|---|
| Creado en las dos bases | **201** | Producto con su `id` | `Location: /api/products/{id}` |
| Cuerpo inválido | **400** | Error, el `message` nombra el campo que falla | — |
| Falla el principal, o falla la réplica (se deshizo el principal) | **503** | Error | — |

- El cliente **no** manda `id`. El BFF genera un UUID nuevo. **(interpretación)** Si el cliente manda un `id`, el BFF lo ignora y genera el suyo.
- Validación inválida ⇒ 400 **sin llamar** a ningún servicio de negocio.

### GET `/api/products`

| Caso | HTTP | Cuerpo | Cabeceras |
|---|---|---|---|
| Desde el principal o la réplica | **200** | Lista de productos (puede ser `[]`) | `X-Data-Source: principal` o `X-Data-Source: replica` |
| Fallan el principal y la réplica | **503** | Error | — |

### GET `/api/products/{id}` (path variable, nunca query param)

| Caso | HTTP | Cuerpo | Cabeceras |
|---|---|---|---|
| Encontrado en el principal o la réplica | **200** | Producto | `X-Data-Source` |
| No existe | **404** | Error | `X-Data-Source` con la fuente que respondió el 404 **(interpretación: "toda respuesta de lectura lleva la cabecera")** |
| Fallan el principal y la réplica | **503** | Error | — |

- **(interpretación)** Un `{id}` que no es un UUID válido no puede existir ⇒ **404**, sin llamar a ningún servicio de negocio. Así no se agrega un 400 que el contrato de GET no lista.

### PUT `/api/products/{id}`

| Caso | HTTP | Cuerpo |
|---|---|---|
| Actualizado en las dos bases | **200** | Producto actualizado |
| Cuerpo inválido | **400** | Error |
| No existe | **404** | Error |
| Falla el principal, o falla la réplica (se restauró el principal) | **503** | Error |

- El `id` sale del path. **(interpretación)** Un `id` en el cuerpo se ignora.

### DELETE `/api/products/{id}`

| Caso | HTTP | Cuerpo |
|---|---|---|
| Eliminado en las dos bases | **204** | Sin cuerpo |
| No existe | **404** | Error |
| Falla el principal, o falla la réplica (se restauró el principal) | **503** | Error |

> **204 solo existe en DELETE exitoso.** Producto no encontrado es **404**, nunca 204.

## 3. Servicios de negocio (principal y réplica): `/products`

| Endpoint | Códigos |
|---|---|
| `POST /products` (el cuerpo **trae** el `id`) | **201** creado · **200** ya existía igual · **409** ya existía distinto · **400** inválido |
| `GET /products` | **200** |
| `GET /products/{id}` | **200** · **404** |
| `PUT /products/{id}` | **200** · **400** · **404** |
| `DELETE /products/{id}` | **204** · **404** |

- `POST /products` con **201** devuelve el producto y `Location: /products/{id}`. Con **200** devuelve el producto existente.
- Los servicios de negocio **no generan ids**. Un POST sin `id` (o con un `id` que no es UUID) es **400**.
- Detalle de 201 / 200 / 409 en `docs/creacion-idempotente.md` (repos BL y BLR).
- Los servicios de negocio **no** envían `X-Data-Source`; esa cabecera la pone el BFF.

## 4. Formatos

### Producto

```json
{
  "id": "3f6c2a8e-6d1b-4c2e-9a77-1b2c3d4e5f60",
  "nombre": "Teclado mecánico",
  "descripcion": "Switches rojos, distribución en español",
  "precio": 59.90,
  "stock": 25
}
```

Nombres de campo exactamente así: `id`, `nombre`, `descripcion` (sin tilde), `precio`, `stock`. Reglas en `docs/dominio-producto.md`.

### Error (mismo formato en los tres servicios)

```json
{
  "timestamp": "2026-12-10T19:30:00Z",
  "status": 503,
  "error": "Service Unavailable",
  "message": "No se pudo replicar el producto; la operación se revirtió",
  "path": "/api/products"
}
```

- Exactamente estos cinco campos. `timestamp` en ISO-8601 UTC. `error` es la frase estándar del código HTTP (`Bad Request`, `Not Found`, `Conflict`, `Service Unavailable`).
- En un 400, `message` nombra el campo que falla. Ejemplo: `"El campo 'precio' debe ser mayor que 0"`.
- Nunca se devuelve el error por defecto de Spring (`/error` con `trace`, `exception`, etc.). Lo arma el `@RestControllerAdvice` de cada servicio (ver `docs/excepciones.md`).

## 5. Lo que nunca cambia

1. El `id` lo genera el BFF y es el mismo en las dos bases.
2. 404 para "no existe"; 204 solo para DELETE exitoso.
3. `X-Data-Source` en las respuestas de lectura del BFF.
4. `Location` en el 201 del BFF.
5. El catálogo de respuestas del informe se **captura** de la implementación, no se escribe a mano.
