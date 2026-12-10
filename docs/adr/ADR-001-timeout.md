# ADR-001: Timeout de 2 segundos por intento en las llamadas del BFF

**Estado:** Aceptado · **Fecha:** 2026-12 · **Autores:** Dennis Perez, Juan Santacruz

## Contexto

`bff-product-service` llama de forma síncrona a `bl-product-service` (8081) y a `bl-product-service-replicate` (8082). Una escritura puede hacer hasta cuatro llamadas en serie (leer el actual, principal, réplica, deshacer) y una lectura dos (principal y réplica).

Un servicio de negocio puede quedar **lento sin caerse** (lo simulamos con `app.delay-ms=3000`). Sin límite, el BFF esperaría lo que tarde el servicio, el cliente vería la petición colgada y **ni los reintentos ni el circuit breaker se activarían**, porque nunca llega una falla que contar. Un principal lento sería peor que uno apagado: no habría fallback a la réplica.

## Decisión

- **2 segundos por intento** en **todas** las llamadas del BFF a los dos servicios de negocio: lecturas, escrituras y deshacer.
- Se aplica en el **cliente HTTP** (`RestClient` con conexión y lectura de 2 s), con el valor en `application.yml` (`app.servicios-negocio.timeout: 2s`).
- Es **por intento**: cada uno de los 3 intentos de ADR-002 tiene sus 2 s.
- El adaptador traduce el timeout (`ResourceAccessException`) a `ServicioDeNegocioNoDisponibleException`, que se reintenta y cuenta para el circuito.

## Alternativas consideradas

1. **`TimeLimiter` de Resilience4j.** Deja el timeout junto a las otras resiliencias, pero exige que los adaptadores devuelvan `CompletableFuture`: la orquestación de escrituras y deshacer se volvería asíncrona sin necesidad, y al vencer el plazo el hilo sigue bloqueado en el socket. El timeout del cliente HTTP corta el socket.
2. **Timeout de 5 s.** Tolera más lentitud, pero con 3 intentos una llamada tardaría hasta 16 s y una lectura con fallback más de 30 s, para servicios locales con H2 que responden en milisegundos.
3. **Timeout de 500 ms.** Detecta antes, pero el primer acceso a H2 tras arrancar o una pausa del recolector de basura podría superarlo y abrir el circuito con fallas falsas.

## Consecuencias

**Se gana:** la lentitud se vuelve una falla medible que activa reintentos, circuito y fallback (E8), y el tiempo máximo de una petición es predecible.

**Se pierde o se complica:**
- **Latencia:** con ADR-002, una llamada que agota los intentos tarda hasta 3 × 2 s + 2 × 0,5 s = **7 s**; una lectura con el principal lento, unos 7 s antes de responder desde la réplica; una escritura con réplica y deshacer lentos, unos 14 s.
- **Falsos negativos en escrituras:** una escritura de 2,1 s se da por fallida aunque se guardó. Por eso BL crea de forma idempotente (201 / 200 / 409) y el DELETE tolera 404 en el reintento.
- Ninguna respuesta legítima de más de 2 s se acepta, y el timeout no aparece en `/actuator`: la evidencia es el log y `application.yml`.
