# bff-product-service

Backend For Frontend del catálogo de productos resiliente. Única entrada del cliente: valida, escribe en los dos servicios de negocio, lee del principal con fallback a la réplica, y aplica timeout, reintentos y circuit breaker. **No tiene base de datos.**

| Servicio | Repo | Puerto | Rol |
|---|---|---|---|
| BFF | `bff-product-service` | 8080 | Este repo. `/api/products` |
| Principal | `bl-product-service` | 8081 | `/products`, H2 `./data/products` |
| Réplica | `bl-product-service-replicate` | 8082 | `/products`, H2 `./data/products-replica` |

Links de los repos (completar): `https://github.com/<usuario>/bff-product-service`, `.../bl-product-service`, `.../bl-product-service-replicate`.

## Requisitos

- JDK 25.
- Gradle wrapper (`./gradlew`), Gradle 9.1 o superior para Java 25 **(verificar al crear el proyecto)**.
- Spring Boot **3.5.x** con soporte de Java 25 (3.5.6 o superior **(verificar en start.spring.io)**). El enunciado pide Java 17+ con **Spring Boot 3**: **no usar Spring Boot 4.x**, que se sale de lo pedido y cambia las dependencias (incluida la de Resilience4j).
- Resilience4j: `io.github.resilience4j:resilience4j-spring-boot3` (2.x) + `spring-boot-starter-aop` + `spring-boot-starter-actuator`.

## Orden de arranque

1. **`bl-product-service`** (8081): `./gradlew bootRun` en su carpeta.
2. **`bl-product-service-replicate`** (8082): `./gradlew bootRun` en su carpeta.
3. **`bff-product-service`** (8080): `./gradlew bootRun` en esta carpeta.

El BFF arranca aunque los servicios de negocio estén apagados (no los llama al iniciar); simplemente sus peticiones responderán 503 o usarán la réplica. El orden de arriba es el que se usa para los escenarios.

Comprobar:

- `GET http://localhost:8080/api/products` ⇒ 200, `[]`, `X-Data-Source: principal`.
- `GET http://localhost:8080/actuator/circuitbreakers` ⇒ el circuito de lecturas en `CLOSED`.
- Consolas H2: `http://localhost:8081/h2-console` y `http://localhost:8082/h2-console`.

## Probar fallas

| Para | Hacer |
|---|---|
| Principal o réplica caídos | Detener ese servicio en IntelliJ (o `Ctrl+C`). |
| Principal lento (timeout) | Levantar el principal con `--app.delay-ms=3000`. |
| Volver a la normalidad | Levantarlo de nuevo sin el argumento. |

Los pasos de cada escenario están en `docs/escenarios.md`.

## Endpoints

| Método y ruta | Códigos |
|---|---|
| `POST /api/products` | 201 (+ `Location`) · 400 · 503 |
| `GET /api/products` | 200 (+ `X-Data-Source`) · 503 |
| `GET /api/products/{id}` | 200 (+ `X-Data-Source`) · 404 · 503 |
| `PUT /api/products/{id}` | 200 · 400 · 404 · 503 |
| `DELETE /api/products/{id}` | 204 · 404 · 503 |
| `GET /actuator/circuitbreakers` | Estado del circuit breaker |

Detalle en `docs/contrato.md`.

## Tests

```
./gradlew test
```

## Documentación

- `AGENTS.md`: guía para asistentes de IA.
- `docs/contrato.md`, `docs/dominio-producto.md`, `docs/excepciones.md`.
- `docs/flujo-escrituras.md`, `docs/flujo-lecturas.md`, `docs/resiliencia.md`, `docs/escenarios.md`.
- `docs/adr/ADR-001-timeout.md`, `docs/adr/ADR-002-reintentos.md`, `docs/adr/ADR-003-circuit-breaker.md`.
- `docs/arquitectura.drawio`, `docs/secuencias.drawio`, `docs/c4.drawio`, `docs/coleccion.postman_collection.json`.
- `docs/git-flow.md`, `docs/reparto-equipo.md`.

Integrantes: Dennis Perez y Juan Santacruz.
