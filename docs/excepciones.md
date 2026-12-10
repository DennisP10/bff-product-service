# Excepciones en bff-product-service: `throw`, `throws` y `try/catch`

> Cada mecanismo tiene un lugar. En el BFF las excepciones son el centro del diseño: son las que deciden si se reintenta, si se abre el circuito, si se va a la réplica y si se deshace.

## 1. Las excepciones

| Excepción | Capa | Tipo | Significa | HTTP final |
|---|---|---|---|---|
| `DatoDeProductoInvalidoException` | dominio | unchecked | Un valor rompe una regla del producto. Lleva el campo. | 400 |
| `ProductoNoEncontradoException` | dominio | checked | El producto no existe. Lleva la `FuenteDeDatos` que respondió. | 404 |
| `ServicioDeNegocioNoDisponibleException` | aplicación (puerto) | checked | Timeout, conexión rechazada o 5xx de un servicio de negocio, o circuito abierto. Lleva qué servicio. | (interna) |
| `PeticionRechazadaPorServicioException` | aplicación (puerto) | checked | El servicio de negocio respondió **400**. Lleva el mensaje. | 400 si viene del principal |
| `ConflictoEnServicioException` | aplicación (puerto) | checked | El servicio de negocio respondió **409** a un POST (el id ya existía con otros datos). | 503 (nunca 409: el contrato 4.1 de POST solo admite 201, 400 o 503) |
| `CatalogoNoDisponibleException` | aplicación | checked | La operación no se pudo completar (principal caído, réplica caída y deshecho, o los dos caídos en lectura). Lleva el mensaje para el cliente. | 503 |

**Por qué checked:** `ServicioDeNegocioNoDisponibleException` es la que obliga a los casos de uso a **actuar**: ir a la réplica o deshacer. Si fuera unchecked, el compilador no avisaría cuando alguien olvide el deshacer. `ProductoNoEncontradoException` y `CatalogoNoDisponibleException` son resultados esperados que el controlador debe dejar pasar al manejador global.

**Por qué unchecked:** `DatoDeProductoInvalidoException` la lanzan los constructores de los Value Objects; ninguno de sus llamadores puede corregirla.

Las checked de aplicación pueden agruparse en una base `sealed` **(propuesta)**.

## 2. `throw`: donde se detecta el problema

| Dónde | Qué lanza |
|---|---|
| Constructores compactos de los Value Objects; traductor DTO → dominio cuando falta un campo | `DatoDeProductoInvalidoException` |
| Adaptadores `ClienteProductosPrincipal` / `ClienteProductosReplica`, al traducir el error HTTP (ver sección 4) | `ServicioDeNegocioNoDisponibleException`, `PeticionRechazadaPorServicioException` (400), `ConflictoEnServicioException` (409), `ProductoNoEncontradoException` (404 en PUT/DELETE) |
| `EscrituraDeProductos`, cuando el principal responde 409 al crear | `CatalogoNoDisponibleException` (503), con log de error, sin llamar a la réplica |
| Fallback del `@Retry` del principal, al recibir `CallNotPermittedException` | `ServicioDeNegocioNoDisponibleException` (circuito abierto) |
| `LecturaDeProductos`, cuando el puerto devuelve `Optional.empty()` | `ProductoNoEncontradoException` con su fuente |
| `EscrituraDeProductos`, cuando `consultarEstadoActual` del principal devuelve `Optional.empty()` antes de actualizar o eliminar | `ProductoNoEncontradoException` (404) |
| `LecturaDeProductos`, cuando la réplica también falla | `CatalogoNoDisponibleException` |
| `EscrituraDeProductos`, cuando el principal falla, o la réplica falla (después del deshacer) | `CatalogoNoDisponibleException` |
| Controlador, al convertir un `{id}` que no es UUID | `ProductoNoEncontradoException` (404, ver `contrato.md`) |

## 3. `throws`: el contrato de quién decide

| Firma | Declara | Por qué |
|---|---|---|
| Métodos del puerto `ServicioDeNegocioProductos` (`crear`, `listar`, `buscarPorId`, `consultarEstadoActual`, `actualizar`, `eliminar`) | `throws ServicioDeNegocioNoDisponibleException, PeticionRechazadaPorServicioException` (más `ConflictoEnServicioException` en `crear`, y `ProductoNoEncontradoException` en `actualizar` y `eliminar`) | El adaptador no sabe si hay que ir a la réplica o deshacer: lo decide el caso de uso. |
| Métodos de los adaptadores que implementan el puerto | Lo mismo que el puerto | Implementan el contrato. |
| `LecturaDeProductos.listar()` / `porId(...)` | `throws ProductoNoEncontradoException, CatalogoNoDisponibleException` | El controlador no decide el código; lo decide el manejador global. |
| `EscrituraDeProductos.crear/actualizar/eliminar(...)` | `throws ProductoNoEncontradoException, PeticionRechazadaPorServicioException, CatalogoNoDisponibleException` | Ídem. |
| Métodos del `ProductoController` | `throws` lo que declaran los casos de uso | Para que llegue al `@RestControllerAdvice`. |

Ninguna firma declara tipos de `RestClient` ni de Resilience4j fuera de `infraestructura/cliente/`.

## 4. `try/catch`: donde se puede hacer algo útil

### 4.1 Adaptadores HTTP (anti-corruption layer)

Dentro de cada método anotado del adaptador, alrededor de la llamada con `RestClient`:

| Atrapa | Lanza |
|---|---|
| `ResourceAccessException` (timeout, conexión rechazada) | `ServicioDeNegocioNoDisponibleException` |
| `HttpServerErrorException` (5xx) | `ServicioDeNegocioNoDisponibleException` |
| `HttpClientErrorException.NotFound` (404) en `buscarPorId` | — devuelve `Optional.empty()` |
| `HttpClientErrorException.NotFound` (404) en `actualizar` / `eliminar` | `ProductoNoEncontradoException` |
| `HttpClientErrorException.NotFound` (404) en `consultarEstadoActual` | — devuelve `Optional.empty()` |
| `HttpClientErrorException.BadRequest` (400) | `PeticionRechazadaPorServicioException` |
| `HttpClientErrorException.Conflict` (409) | `ConflictoEnServicioException` |

**El `try/catch` va dentro del método anotado,** para que Retry y CircuitBreaker vean ya las excepciones traducidas y las clasifiquen con `retryExceptions` / `ignoreExceptions`. Si la traducción se hiciera afuera, Resilience4j vería tipos de Spring y habría que configurar la lista con ellos, y la regla "no reintentar 4xx" dependería del cliente HTTP.

La traducción es igual en los dos adaptadores: se extrae a `TraductorDeErroresHttp` y la usan ambos.

### 4.2 `LecturaDeProductos` (fallback a la réplica)

```
intentar leer del principal
  atrapar ServicioDeNegocioNoDisponibleException
    log WARN "Principal no disponible, leyendo de la réplica: <causa>"
    intentar leer de la réplica
      atrapar ServicioDeNegocioNoDisponibleException
        lanzar CatalogoNoDisponibleException
```

`ProductoNoEncontradoException` **no** se atrapa aquí: un 404 no va a la réplica.

### 4.3 `EscrituraDeProductos` (deshacer)

```
escribir en el principal
  atrapar ServicioDeNegocioNoDisponibleException → lanzar CatalogoNoDisponibleException (503, sin réplica)
  atrapar ConflictoEnServicioException (solo en crear) → log ERROR y lanzar CatalogoNoDisponibleException (503, sin réplica)
  (PeticionRechazadaPorServicioException y ProductoNoEncontradoException no se atrapan: llegan al cliente como 400 / 404)
escribir en la réplica
  atrapar ServicioDeNegocioNoDisponibleException, PeticionRechazadaPorServicioException, ConflictoEnServicioException o ProductoNoEncontradoException
    log WARN "Falló la réplica, deshaciendo en el principal id=<uuid>"
    intentar deshacer en el principal
      atrapar ServicioDeNegocioNoDisponibleException, PeticionRechazadaPorServicioException o ConflictoEnServicioException
        log ERROR "INCONSISTENCIA producto id=<uuid> ..."
    lanzar CatalogoNoDisponibleException (503)
```

Excepciones a la regla de arriba (ver `flujo-escrituras.md`): en **eliminar**, un `ProductoNoEncontradoException` de la réplica (404) es **éxito**, no falla; en el **deshacer de crear**, un 404 del principal también es éxito (el producto ya no está).

Detalle de cada operación en `flujo-escrituras.md`.

### 4.4 `ManejadorErrores` (`@RestControllerAdvice`)

| Excepción | HTTP | `message` |
|---|---|---|
| `DatoDeProductoInvalidoException` | 400 | El de `dominio-producto.md` |
| `HttpMessageNotReadableException` (JSON ilegible) | 400 | `El cuerpo de la petición no es un producto válido` |
| `PeticionRechazadaPorServicioException` (solo puede llegar del principal) | 400 | El que mandó el principal |
| `ConflictoEnServicioException` | — | No llega aquí: `EscrituraDeProductos` la convierte en `CatalogoNoDisponibleException` (503). Si llegara, es un error de programación. |
| `ProductoNoEncontradoException` | 404 | `No existe un producto con id <uuid>` |
| `CatalogoNoDisponibleException` | 503 | El de la excepción |

En el 400 de validación se registra el log de E2 (`... No se llamó a ningún servicio de negocio`). El 404 lleva `X-Data-Source` con la fuente que trae la excepción.

**(Propuesta)** Un último `@ExceptionHandler` para lo no previsto: 500 con el formato del contrato y el stack trace en el log.

## 5. Prohibido

- `catch (Exception e)` o `catch (Throwable t)` en aplicación o en los adaptadores.
- `catch` vacío, o que solo hace `printStackTrace()`.
- Atrapar `CallNotPermittedException` fuera de `infraestructura/cliente/`.
- Atrapar `ProductoNoEncontradoException` para ir a la réplica.
- Responder éxito desde un `catch`.
