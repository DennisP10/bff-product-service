# Reparto del equipo: 50 % cada uno en cada repo (propuesta)

> Integrantes: **Dennis Perez (DP)** y **Juan Santacruz (JS)**.
> **Regla:** el 50/50 se cumple **dentro de cada uno de los tres repos**, no sumando entre repos. Cada integrante hace aproximadamente la mitad del trabajo y de los commits de `bff-product-service`, de `bl-product-service` y de `bl-product-service-replicate`.
> Es una **propuesta**: los pesos son estimados. Si mueven una tarea, compensen con otra del mismo repo. Flujo de ramas y commits en `docs/git-flow.md`.

## 1. Cómo se logra el 50/50

1. **Se reparte por capas, no por repos.** En cada repo, uno toma dominio + aplicación y el otro infraestructura, o el equivalente en el BFF.
2. **Los dos servicios de negocio se cruzan.** Lo que uno hace en `bl-product-service`, el otro lo porta a `bl-product-service-replicate`, y al revés. Así los dos tocan todas las capas y ninguno queda solo copiando.
3. **Una tarea = una rama `feature/*` = un PR revisado por el otro.** La revisión también cuenta como aprendizaje del código ajeno.
4. **Cada tarea trae sus tests.** Quien escribe la clase escribe su test.
5. **Revisión semanal** con `git shortlog -sne main` (o sobre `develop` mientras no haya release). Si alguien queda fuera de 40–60 % en un repo, toma la siguiente tarea de ese repo.

## 2. `bl-product-service` (principal, 8081)

| # | Tarea | Rama sugerida | Dueño | Peso |
|---|---|---|---|---|
| 1 | Esqueleto Gradle (Spring Boot, Java 25), `.gitignore`, `application.yml` base con puerto 8081 | `feature/chore-esqueleto` | JS | 1 |
| 2 | Subir estos MDs (`AGENTS.md`, `docs/`) | `feature/docs-guia-ia` | DP | 1 |
| 3 | Value Objects (`ProductoId`, `Nombre`, `Descripcion`, `Precio`, `Stock`) y `Producto`, con tests | `feature/dominio-value-objects` | JS | 3 |
| 4 | Excepciones de dominio y `@RestControllerAdvice` con el formato de error | `feature/web-manejo-errores` | JS | 2 |
| 5 | Caso de uso registrar con creación idempotente (201 / 200 / 409), con tests | `feature/aplicacion-registro-idempotente` | JS | 3 |
| 6 | Casos de uso consultar, actualizar y eliminar, con tests | `feature/aplicacion-consultar-actualizar-eliminar` | DP | 2 |
| 7 | Persistencia: entidad JPA, repositorio, mapper, H2 en archivo, consola H2 | `feature/persistencia-h2-archivo` | DP | 3 |
| 8 | Controlador `/products`, DTOs y traducción DTO ↔ dominio | `feature/web-controlador-productos` | DP | 2 |
| 9 | Retardo `app.delay-ms` | `feature/web-retardo-configurable` | JS | 1 |
| 10 | README (cómo levantar, consola H2, cómo usar `app.delay-ms`) | `feature/docs-readme` | DP | 1 |
| | **Total** | | **JS 10 · DP 9** | 19 |

## 3. `bl-product-service-replicate` (réplica, 8082)

Mismo contenido que el principal, **con los dueños cruzados**. Quien porta una parte la revisa contra el contrato, no la copia a ciegas: puerto 8082, archivo H2 propio, nombre de la aplicación propio.

| # | Tarea | Rama sugerida | Dueño | Peso |
|---|---|---|---|---|
| 1 | Esqueleto Gradle, `.gitignore`, `application.yml` con puerto 8082 | `feature/chore-esqueleto` | DP | 1 |
| 2 | Subir estos MDs | `feature/docs-guia-ia` | JS | 1 |
| 3 | Value Objects y `Producto`, con tests | `feature/dominio-value-objects` | DP | 3 |
| 4 | Excepciones de dominio y `@RestControllerAdvice` | `feature/web-manejo-errores` | DP | 2 |
| 5 | Registrar con creación idempotente, con tests | `feature/aplicacion-registro-idempotente` | DP | 3 |
| 6 | Consultar, actualizar y eliminar, con tests | `feature/aplicacion-consultar-actualizar-eliminar` | JS | 2 |
| 7 | Persistencia JPA + H2 en archivo propio + consola H2 | `feature/persistencia-h2-archivo` | JS | 3 |
| 8 | Controlador `/products` y DTOs | `feature/web-controlador-productos` | JS | 2 |
| 9 | Retardo `app.delay-ms` | `feature/web-retardo-configurable` | DP | 1 |
| 10 | README | `feature/docs-readme` | JS | 1 |
| | **Total** | | **DP 10 · JS 9** | 19 |

Sumando los dos servicios de negocio, cada uno queda con 19 de 38.

## 4. `bff-product-service` (8080)

| # | Tarea | Rama sugerida | Dueño | Peso |
|---|---|---|---|---|
| 1 | Esqueleto Gradle, dependencias (Web, Actuator, Resilience4j, AOP), puerto 8080 | `feature/chore-esqueleto` | DP | 1 |
| 2 | Subir estos MDs | `feature/docs-guia-ia` | JS | 1 |
| 3 | Value Objects, `Producto` y validación de entrada (400 sin llamar a nadie), con tests | `feature/dominio-validacion-entrada` | JS | 3 |
| 4 | Controlador `/api/products`, DTOs, `Location`, `@RestControllerAdvice` | `feature/web-controlador-y-errores` | JS | 2 |
| 5 | Adaptadores HTTP a principal y réplica: `RestClient`, timeout de 2 s, traducción de errores (ACL) | `feature/cliente-http-adaptadores` | DP | 3 |
| 6 | Configuración de reintentos y circuit breaker, actuator, logs de cada intento | `feature/resiliencia-configuracion` | DP | 2 |
| 7 | Lecturas: principal con fallback a réplica, 404 sin fallback, `X-Data-Source`, con tests | `feature/lecturas-fallback-replica` | DP | 3 |
| 8 | Escrituras: crear con deshacer, con tests | `feature/escrituras-crear-con-deshacer` | JS | 2 |
| 9 | Escrituras: actualizar y eliminar con deshacer, log `INCONSISTENCIA`, con tests | `feature/escrituras-actualizar-eliminar-con-deshacer` | JS | 3 |
| 10 | ADR-001 (timeout) y ADR-003 (circuit breaker) | `feature/docs-adr-001-003` | DP | 2 |
| 11 | ADR-002 (reintentos) | `feature/docs-adr-002` | JS | 1 |
| 12 | `arquitectura.drawio` y `secuencias.drawio` (secuencia 2: lectura con principal caído) | `feature/diagramas-arquitectura-secuencia-2` | DP | 2 |
| 13 | `c4.drawio` (niveles 1 y 2) y `secuencias.drawio` (secuencia 1: crear con réplica caída) | `feature/diagramas-c4-secuencia-1` | JS | 2 |
| 14 | `coleccion.postman_collection.json`: escrituras (JS) y lecturas + actuator (DP) | `feature/docs-postman-escrituras` / `feature/docs-postman-lecturas` | JS + DP | 1 + 1 |
| 15 | README con el orden de arranque de los tres servicios | `feature/docs-readme` | DP | 1 |
| | **Total** | | **JS 15 · DP 15** | 30 |

`secuencias.drawio` es un solo archivo con dos páginas. Para no pisarse, uno lo crea con su página y el otro agrega la suya en un PR posterior.

## 5. Fuera de los repos (informe final y evidencias)

| Parte | Dueño |
|---|---|
| E1–E4 (escrituras): ejecutar y capturar | JS |
| E5–E10 (lecturas y resiliencias): ejecutar y capturar | DP |
| Catálogo de respuestas (sección 4.1), capturado de la implementación | JS: POST, PUT, DELETE · DP: GET lista, GET por id |
| Informe: portada, repositorios y hashes, arquitectura y secuencias, C4 | JS |
| Informe: ADR, resiliencias (fragmento de `application.yml` y orden), evidencias | DP |

**Nombre del archivo del informe** (obligatorio, sección 9.2 del enunciado): `informe-tarea-bff-perez-santacruz.pdf`. Se entrega solo por el EVEA.

## 6. Orden recomendado

1. Esqueletos y MDs de los tres repos (tareas 1 y 2 de cada tabla).
2. Dominio y manejo de errores en `bl-product-service` (JS) mientras DP hace persistencia.
3. Cerrar `bl-product-service`, después portar a `bl-product-service-replicate` con dueños cruzados.
4. BFF: dominio y adaptadores HTTP en paralelo (JS y DP), luego lecturas y escrituras en paralelo.
5. ADRs y diagramas cuando el código ya existe, para que coincidan con él.
6. `release/1.0.0` en los tres repos, escenarios, informe.
