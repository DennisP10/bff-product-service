# Resiliencia: valores exactos y orden

> Fuente: enunciado oficial, sección 3.3. **Los valores no se cambian.** Lo que se justifica en los ADR es por qué tienen sentido en este sistema.

## 1. Qué se aplica a cada llamada

| Llamada del BFF | Timeout 2 s | Reintentos (3 intentos) | Circuit breaker |
|---|---|---|---|
| Principal: listar, obtener por id | Sí | Sí | **Sí** |
| Principal: crear, actualizar, eliminar | Sí | Sí | No |
| Principal: deshacer (eliminar / actualizar / recrear) | Sí | Sí | No |
| Principal: leer el producto antes de actualizar o eliminar (`consultarEstadoActual`) | Sí | Sí | **No** (el enunciado limita el circuit breaker a listar y obtener por id; esta lectura es parte de una escritura) |
| Réplica: cualquier llamada | Sí | Sí | No |

## 2. Valores

### Timeout

| Parámetro | Valor |
|---|---|
| Tiempo máximo por intento | **2 segundos** |

**Decisión del equipo (ver ADR-001):** el timeout se aplica en el cliente HTTP (`RestClient` con tiempo de conexión y de lectura de 2 s), configurado por una propiedad propia, por ejemplo `app.servicios-negocio.timeout: 2s`. Un timeout del cliente HTTP lanza `ResourceAccessException`, que el adaptador traduce a "servicio no disponible" y que sí se reintenta.

> Alternativa válida: `TimeLimiter` de Resilience4j (`resilience4j.timelimiter...timeoutDuration: 2s`). Exige que los métodos del adaptador devuelvan `CompletableFuture`. Si el equipo la elige, actualizar ADR-001, `flujo-lecturas.md`, `flujo-escrituras.md` y esta tabla.

### Reintentos (Resilience4j Retry)

| Propiedad (`resilience4j.retry.configs.default.*`) | Valor | Por qué |
|---|---|---|
| `maxAttempts` | `3` | El original más 2 reintentos. |
| `waitDuration` | `500ms` | Espera fija entre intentos. |
| `retryExceptions` | la excepción del adaptador para "servicio no disponible" (timeout, conexión rechazada, 5xx) | Solo eso se reintenta. |
| `ignoreExceptions` | las excepciones de 4xx (producto no encontrado, petición rechazada) | **Nunca se reintenta un 4xx.** |

Instancias (nombres **propuestos**): `principal` y `replica`, ambas con `baseConfig: default`.

### Circuit breaker (Resilience4j CircuitBreaker)

| Propiedad (`resilience4j.circuitbreaker.instances.principal-lecturas.*`) | Valor |
|---|---|
| `slidingWindowType` | `COUNT_BASED` |
| `slidingWindowSize` | `10` |
| `minimumNumberOfCalls` | `5` |
| `failureRateThreshold` | `50` |
| `waitDurationInOpenState` | `10s` |
| `permittedNumberOfCallsInHalfOpenState` | `3` |
| `automaticTransitionFromOpenToHalfOpenEnabled` | `true` **(propuesta: así el actuator muestra `HALF_OPEN` a los 10 s sin esperar a una petición, lo que facilita la evidencia de E7)** |
| `recordExceptions` | la excepción de "servicio no disponible" |
| `ignoreExceptions` | las excepciones de 4xx |
| `registerHealthIndicator` | `true` |

Un 404 en "obtener por id" no lanza excepción: el adaptador devuelve `Optional.empty()`, así que la llamada cuenta como **exitosa** para el circuito. Eso cumple "el circuit breaker no lo cuenta como error".

### Actuator

| Propiedad | Valor |
|---|---|
| `management.endpoints.web.exposure.include` | `health,circuitbreakers,circuitbreakerevents,retries,retryevents` |
| `management.health.circuitbreakers.enabled` | `true` |

Endpoints útiles para la evidencia: `/actuator/circuitbreakers` (estado), `/actuator/circuitbreakerevents` (transiciones), `/actuator/retryevents` (cada reintento).

## 3. Orden en que se aplican

Con las anotaciones de Resilience4j el orden por defecto es, de afuera hacia adentro:

```
Retry ( CircuitBreaker ( llamada HTTP con timeout de 2 s ) )
```

El equipo usa **ese orden por defecto**. Consecuencias que hay que conocer:

1. **Cada intento pasa por el circuito.** Una petición de lectura que agota sus 3 intentos registra **3 fallas** en la ventana. Con mínimo 5 llamadas y 50 %, el circuito se abre en la **segunda** petición fallida (6 llamadas, 100 % de falla). Va en las consecuencias de ADR-003.
2. **Con el circuito abierto,** el `CircuitBreaker` lanza `CallNotPermittedException` sin llamar al principal. Esa excepción **no** está en `retryExceptions`, así que el Retry no la reintenta: la petición pasa a la réplica de inmediato (E6, "sin esperar el timeout").
3. **El fallback a la réplica ocurre después de los 3 intentos,** no después del primero. Por eso el fallback **no** se declara en `@CircuitBreaker(fallbackMethod=...)`: eso saltaría a la réplica en el primer intento fallido y E8 no mostraría los 3 intentos.

### Dónde va el fallback (decisión del equipo)

- La lectura previa a PUT y DELETE es un método aparte del puerto, `consultarEstadoActual(ProductoId)`, que en el adaptador del principal lleva **solo** `@Retry(name = "principal")`. Así no suma llamadas a la ventana del circuito ni depende de su estado.
- El adaptador del principal tiene, en sus métodos de lectura (`listar`, `buscarPorId`), `@Retry(name = "principal", fallbackMethod = "...")` y `@CircuitBreaker(name = "principal-lecturas")`.
- El `fallbackMethod` del `@Retry` recibe **solo** `CallNotPermittedException` y la convierte en la excepción de "servicio no disponible" del puerto. Así la capa de aplicación no conoce tipos de Resilience4j.
- Cualquier otra excepción (incluida la de "no disponible" tras agotar los intentos) no tiene fallback que coincida y se propaga tal cual **(verificar con E6 y E9: Resilience4j elige el fallback por el tipo de excepción y relanza si ninguno coincide)**.
- El paso a la réplica lo decide `LecturaDeProductos` con un `try/catch` (ver `flujo-lecturas.md` y `excepciones.md`). Es explícito, se prueba con un fake y no depende de la magia de AOP.

### Requisitos técnicos de las anotaciones

- Dependencia `spring-boot-starter-aop`; sin ella las anotaciones no hacen nada y no hay error.
- Las anotaciones solo funcionan si el método se llama **desde otro bean** (proxy de Spring). Un método anotado llamado desde la misma clase no aplica la resiliencia.

## 4. Latencias máximas (para los ADR y para no asustarse en las pruebas)

| Caso | Tiempo máximo aproximado |
|---|---|
| Una llamada que agota los 3 intentos por timeout | 3 × 2 s + 2 × 0,5 s = **7 s** |
| La misma, por conexión rechazada (servicio apagado) | ≈ 2 × 0,5 s = **1 s** (el rechazo es inmediato) |
| Lectura con principal lento (E8) y réplica bien | ≈ 7 s + respuesta de la réplica |
| Lectura con principal y réplica lentos | ≈ **14 s** y 503 |
| Lectura con el circuito abierto | milisegundos hasta la réplica |
| Crear con réplica lenta y deshacer bien | principal + 7 s + deshacer ≈ **8 s** |
| Crear con réplica y deshacer agotando intentos | ≈ **14 s** y log `INCONSISTENCIA` |
| Actualizar en el peor caso teórico (leer + actualizar principal + réplica + deshacer, cada uno al límite) | ≈ **28 s** |

## 5. Logs de cada intento

Para E3 y E8 el log debe mostrar los 3 intentos. Propuesta:

- El adaptador registra cada llamada: `Llamando a replica POST /products id=<uuid>`. Como el Retry vuelve a invocar el método, aparece una línea por intento.
- Un listener de eventos del `RetryRegistry` registra `Reintento <n> hacia <instancia> tras: <causa>` y, al final, `Reintentos agotados hacia <instancia>`.
- El texto exacto puede cambiar; lo que no puede faltar es que se vean los 3 intentos y su causa.
