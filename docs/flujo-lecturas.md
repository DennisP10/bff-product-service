# Flujo de lecturas: principal con circuit breaker, réplica como fallback

> Fuente: enunciado oficial, sección 3.2. Lo hace `aplicacion/LecturaDeProductos`.
> Valores y orden de las resiliencias en `resiliencia.md`.

## 1. Reglas

1. Se lee **solo del principal**, a través del circuit breaker `principal-lecturas` (con timeout y reintentos).
2. Si el principal **falla** (timeout, conexión rechazada o 5xx después de los 3 intentos) **o el circuito está abierto** ⇒ se lee de la réplica (con timeout y reintentos, sin circuit breaker).
3. Si la réplica también falla ⇒ **503**.
4. **Un 404 del principal no es una falla:** el producto no existe. El BFF responde **404**, **no** va a la réplica y el circuit breaker **no** lo cuenta como error.
5. **Toda respuesta de lectura lleva `X-Data-Source: principal` o `X-Data-Source: replica`**, según de dónde salió el dato.

## 2. Listar — `GET /api/products`

| Situación | Respuesta | `X-Data-Source` |
|---|---|---|
| Principal responde 200 | **200** con la lista (puede ser `[]`) | `principal` |
| Principal falla o circuito abierto; réplica responde 200 | **200** con la lista de la réplica | `replica` |
| Principal y réplica fallan | **503** | — |

## 3. Obtener por id — `GET /api/products/{id}`

| Situación | Respuesta | `X-Data-Source` |
|---|---|---|
| `{id}` no es UUID | **404** sin llamar a nadie **(interpretación, ver `contrato.md`)** | — |
| Principal responde 200 | **200** con el producto | `principal` |
| Principal responde 404 | **404**, sin ir a la réplica | `principal` **(interpretación)** |
| Principal falla o circuito abierto; réplica responde 200 | **200** con el producto | `replica` |
| Principal falla o circuito abierto; réplica responde 404 | **404** | `replica` **(interpretación)** |
| Principal y réplica fallan | **503** | — |

## 4. Cómo viaja cada caso por las capas

| Lo que pasa en HTTP | Lo que devuelve el adaptador del principal | Qué ve el circuito | Qué hace `LecturaDeProductos` |
|---|---|---|---|
| 200 | El producto / la lista | Éxito | Devuelve con fuente `PRINCIPAL` |
| 404 | `Optional.empty()` | **Éxito** (no hubo excepción) | Lanza "no encontrado" con fuente `PRINCIPAL` ⇒ 404 |
| Timeout / conexión rechazada / 5xx (3 veces) | Lanza "servicio no disponible" | 3 fallas | Atrapa y va a la réplica |
| Circuito abierto | El fallback del `@Retry` convierte `CallNotPermittedException` en "servicio no disponible" | No llama | Atrapa y va a la réplica, sin esperar |

`LecturaDeProductos` devuelve un resultado que lleva el dato **y** su `FuenteDeDatos`. El controlador convierte la fuente en la cabecera. Así el caso de uso no sabe de HTTP y el controlador no sabe de fallback.

## 5. Estados del circuito que se deben poder mostrar

| Estado | Cuándo | Qué hace la lectura |
|---|---|---|
| `CLOSED` | Normal | Llama al principal |
| `OPEN` | ≥ 50 % de fallas en las últimas 10 llamadas (mínimo 5) | No llama al principal; va directo a la réplica |
| `HALF_OPEN` | 10 s después de abrirse | Deja pasar 3 llamadas de prueba al principal |
| `CLOSED` otra vez | Las llamadas de prueba salen bien (< 50 % de fallas) | Vuelve a `X-Data-Source: principal` |
| `OPEN` otra vez | Las llamadas de prueba fallan | Otros 10 s directo a la réplica |

Se consulta en `GET /actuator/circuitbreakers` y las transiciones en `GET /actuator/circuitbreakerevents`.

## 6. Diagrama que corresponde

`docs/secuencias.drawio`, página "Secuencia 2 — obtener por id con el principal caído", en dos partes:

**Circuito cerrado:**

```
Cliente → BFF: GET /api/products/{id}
BFF → Principal: GET /products/{id} (intento 1)   ✕ timeout 2 s / conexión rechazada
BFF → Principal: GET /products/{id} (intento 2)   ✕
BFF → Principal: GET /products/{id} (intento 3)   ✕
BFF → Réplica: GET /products/{id}                 ← 200
BFF → Cliente                                     ← 200, X-Data-Source: replica
```

**Circuito abierto:**

```
Cliente → BFF: GET /api/products/{id}
BFF: circuit breaker OPEN, no llama al principal
BFF → Réplica: GET /products/{id}                 ← 200
BFF → Cliente                                     ← 200, X-Data-Source: replica
```

Cada flecha de respuesta lleva su código HTTP.
