# ADR-003: Circuit breaker en las lecturas al principal, con fallback a la réplica

**Estado:** Aceptado · **Fecha:** 2026-12 · **Autores:** Dennis Perez, Juan Santacruz

## Contexto

Las lecturas (`GET /api/products` y `GET /api/products/{id}`) van a `bl-product-service`. Con el principal caído o lento, timeout (ADR-001) y reintentos (ADR-002) hacen que **cada** lectura gaste hasta 7 s antes de pasar a `bl-product-service-replicate`. Si el principal sigue caído varios minutos, todos los clientes pagan esos 7 s aunque ya se sabe que va a fallar, y el principal recibe tres llamadas por petición mientras intenta recuperarse.

La réplica tiene los mismos datos (recibe todas las escrituras con el mismo UUID), así que es un fallback válido para leer.

## Decisión

- Circuit breaker de Resilience4j `principal-lecturas`, **solo en las lecturas al principal** (listar y obtener por id). Ni en escrituras, ni en la lectura previa a PUT/DELETE, ni en la réplica.
- Valores de la sección 3.3: ventana de las **últimas 10 llamadas**, **mínimo 5**, abre con **50 %** de fallas, **10 s abierto**, **3 llamadas** en semiabierto, con paso automático a semiabierto.
- Solo cuenta como falla `ServicioDeNegocioNoDisponibleException`. **Un 404 no es falla:** el adaptador devuelve `Optional.empty()`, el BFF responde 404 y no va a la réplica.
- Con el circuito abierto, o tras agotar los intentos, se lee de la réplica con `X-Data-Source: replica`; si también falla, 503. Estado en `/actuator/circuitbreakers`.

## Alternativas consideradas

1. **Sin circuit breaker, solo timeout, reintentos y fallback.** Funciona, pero cada lectura con el principal caído tarda hasta 7 s y castiga al principal mientras se recupera.
2. **Circuit breaker también en escrituras.** Las escrituras no tienen fallback (sin principal el enunciado exige 503), así que solo cambiaría "503 en 7 s" por "503 inmediato", y un problema de escritura cambiaría el comportamiento de las lecturas.
3. **Ventana por tiempo (`TIME_BASED`).** Más estable con mucho tráfico, pero en las pruebas el tráfico es bajo e irregular y tardaría en reaccionar. La ventana por conteo responde a las últimas peticiones reales.

## Consecuencias

**Se gana:** con el principal caído, las lecturas responden desde la réplica en milisegundos (E6); el principal deja de recibir lecturas mientras se recupera y el sistema vuelve a él solo (E7).

**Se pierde o se complica:**
- **Se abre rápido:** cada intento de ADR-002 cuenta en la ventana, así que **dos** lecturas fallidas (6 llamadas) bastan. Una falla momentánea puede mandar todas las lecturas a la réplica al menos 10 s.
- **Durante esos 10 s se lee de la réplica aunque el principal ya esté bien.** Si quedó una `INCONSISTENCIA`, el cliente podría ver datos distintos según la fuente; para eso está `X-Data-Source`.
- **En semiabierto, 2 fallas de 3 lo vuelven a abrir**, y esas peticiones de prueba pagan la latencia de los reintentos.
- El estado vive en la memoria del BFF: al reiniciarlo vuelve a `CLOSED`. Con varias instancias, cada una tendría su propio circuito.
