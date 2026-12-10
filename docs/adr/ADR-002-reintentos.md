# ADR-002: Tres intentos con 500 ms de espera, solo ante fallas transitorias

**Estado:** Aceptado · **Fecha:** 2026-12 · **Autores:** Dennis Perez, Juan Santacruz

## Contexto

Un servicio de negocio puede fallar de forma **momentánea**: se está reiniciando, se cortó una conexión o un pico de lentitud superó el timeout de 2 s (ADR-001). Sin reintentos, una falla así sale cara:

- En una **escritura a la réplica** obliga a **deshacer** en el principal y responder 503, aunque un segundo intento habría funcionado.
- En una **lectura** manda al cliente a la réplica o suma una falla al circuit breaker, que podría abrirse sin que el principal esté caído.

Reintentar lo que no va a cambiar es dañino: un **400** o un **404** dan la misma respuesta en cada intento, y reintentarlos solo agrega latencia y fallas falsas al circuito.

## Decisión

- **3 intentos en total** (el original más 2) con **500 ms de espera fija**, con Resilience4j Retry (`maxAttempts: 3`, `waitDuration: 500ms`).
- En **todas** las llamadas del BFF a los dos servicios: lecturas, escrituras y deshacer. Instancias `principal` y `replica`.
- **Solo se reintenta** `ServicioDeNegocioNoDisponibleException` (timeout, conexión rechazada o 5xx). **Nunca un 4xx**: 400, 404 y 409 se traducen a excepciones en `ignoreExceptions`.
- Retry **por fuera** del circuit breaker (orden por defecto): con el circuito abierto, `CallNotPermittedException` no se reintenta y la lectura va directo a la réplica.

## Alternativas consideradas

1. **Reintentos sin espera.** Más rápidos, pero los tres caerían dentro del mismo corte o reinicio: tres fallas en milisegundos y el circuito abierto casi de inmediato.
2. **Backoff exponencial.** Útil con muchos clientes contra un servicio sobrecargado. Aquí hay un solo BFF y dos servicios locales; no compensa la latencia extra sumada al timeout por intento.
3. **Cinco intentos.** Más tolerancia, pero una llamada tardaría hasta 12 s y una escritura con deshacer más de 24 s.

## Consecuencias

**Se gana:** una falla momentánea no provoca un deshacer ni un 503 innecesario, y los 4xx responden de inmediato con su código.

**Se pierde o se complica:**
- **Latencia:** en el peor caso una llamada tarda 3 × 2 s + 2 × 0,5 s = **7 s** antes de rendirse; con el servicio apagado, ≈ 1 s.
- **Escrituras repetidas:** un intento que sí se guardó pero cuya respuesta no llegó se vuelve a enviar. Por eso BL y BLR responden 200 a un POST repetido igual, y el BFF trata un 404 en un DELETE reintentado como éxito.
- **El circuito se llena tres veces más rápido:** cada intento cuenta en la ventana de ADR-003; dos lecturas fallidas bastan para abrirlo.
- **Más carga sobre un servicio que ya está mal:** hasta 3 llamadas por petición. Aceptable con un BFF; con muchos clientes haría falta backoff con jitter.
