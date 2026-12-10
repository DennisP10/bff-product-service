# AGENTS.md — bff-product-service

> Instrucciones para cualquier asistente de IA (Claude, Copilot, ChatGPT, Cursor, etc.) que trabaje en este repositorio.
> Si tu herramienta lee otro nombre de archivo (`CLAUDE.md`, `.github/copilot-instructions.md`), copia este contenido allí.

## 1. Qué es este repo

- **bff-product-service**: Backend For Frontend del catálogo de productos. Puerto **8080**, expone `/api/products`. **No tiene base de datos.**
- Única puerta de entrada del cliente (Postman / curl). Valida, orquesta las llamadas a los dos servicios de negocio y aplica las resiliencias:
  - `bl-product-service` (principal) en `http://localhost:8081/products`.
  - `bl-product-service-replicate` (réplica) en `http://localhost:8082/products`.
- **Escrituras** (crear, actualizar, eliminar): primero el principal, luego la réplica; si la réplica falla, se deshace en el principal.
- **Lecturas** (listar, obtener por id): solo el principal, con circuit breaker; si falla o el circuito está abierto, la réplica.
- Trabajo grupal de Arquitectura de Cloud Computing (Universidad Católica de Cuenca). Integrantes: Dennis Perez y Juan Santacruz.
- Stack: IntelliJ IDEA, Gradle (Kotlin DSL), Java 25, Spring Boot 3.5.x (**nunca 4.x**: el enunciado pide Spring Boot 3), Spring Web (`RestClient`), Spring Boot Actuator, Resilience4j (`resilience4j-spring-boot3`) con Spring AOP.

## 2. Cómo debes ayudar (obligatorio)

1. **Los estudiantes escriben el código.** Tú explicas cómo pensarlo, indicas en qué clase o capa va, revisas lo que escriben y explicas los errores del compilador y de los logs. No entregues implementaciones completas de clases ni de features. Fragmentos cortos de sintaxis o de configuración están bien si se piden.
2. Si piden "dame todo el código", recuérdales esta regla y ofrece guiarlos paso a paso.
3. **No inventes.** Códigos HTTP, campos, rutas, cabeceras y **valores de resiliencia** salen de `docs/`. Si algo no está, dilo y pregunta.
4. Si el código contradice `docs/`, señálalo con el archivo y la regla concreta.
5. Si un doc parece contradecir el enunciado oficial del docente (PDF), manda el PDF: avisa para que corrijan el doc.
6. Responde en español.

## 3. Lee primero, en este orden

1. `docs/contrato.md` — endpoints, códigos HTTP y formatos. Idéntico en los tres repos.
2. `docs/dominio-producto.md` — campos, reglas y mensajes de 400. Idéntico en los tres repos.
3. `docs/resiliencia.md` — valores exactos de timeout, reintentos y circuit breaker, y su orden.
4. `docs/flujo-escrituras.md` — crear, actualizar y eliminar en los dos, y cómo se deshace cada uno.
5. `docs/flujo-lecturas.md` — principal con circuit breaker, fallback a réplica, `X-Data-Source`.
6. `docs/excepciones.md` — dónde va `throw`, `throws` y `try/catch` en este repo.
7. `docs/escenarios.md` — E1 a E10 y la evidencia de cada uno.
8. `docs/adr/` — por qué se decidió cada resiliencia.
9. `docs/git-flow.md` y `docs/reparto-equipo.md` — ramas, commits y quién hace qué.

## 4. Innegociables

1. **El BFF genera el `id` (UUID)** al crear y lo manda a los dos servicios. Nadie más genera ids.
2. **Validar antes de llamar.** Cuerpo inválido ⇒ 400 sin llamar a ningún servicio de negocio, y un log que lo muestre.
3. **Escrituras:** principal primero. Si el principal falla ⇒ 503 y no se llama a la réplica. Si la réplica falla ⇒ deshacer en el principal y 503. Si el deshacer falla ⇒ log de error con el id y el texto `INCONSISTENCIA`, y 503. **Nunca 201/200/204 si la réplica falló.**
4. **Error de cliente del principal (400 o 404)** ⇒ el BFF devuelve ese mismo código y no llama a la réplica.
5. **Lecturas solo del principal**, con circuit breaker. Fallback a la réplica ante timeout, conexión rechazada, 5xx o circuito abierto. Si la réplica también falla ⇒ 503.
6. **Un 404 del principal no es una falla:** se responde 404, no se va a la réplica y el circuit breaker no lo cuenta.
7. **`X-Data-Source: principal` o `X-Data-Source: replica`** en toda respuesta de lectura.
8. **Resiliencias con los valores de la sección 3.3 del enunciado, tal cual:** timeout 2 s por intento; 3 intentos en total con 500 ms entre intentos, solo ante timeout, conexión rechazada o 5xx, **nunca 4xx**; circuit breaker con ventana 10, mínimo 5, 50 %, 10 s abierto, 3 llamadas en semiabierto, visible en `/actuator/circuitbreakers`.
9. **Formato de error del contrato** en todos los errores.
10. **404 para "no existe"; 204 solo en DELETE exitoso.**

## 5. Arquitectura y convenciones

Arquitectura hexagonal liviana. El dominio y la aplicación no dependen de Spring Web, ni de `RestClient`, ni de Resilience4j.

```
src/main/java/<paquete-base>/producto/
├── dominio/            Producto, ProductoId, Nombre, Descripcion, Precio, Stock,
│                       FuenteDeDatos (PRINCIPAL, REPLICA), excepciones de dominio
├── aplicacion/
│   ├── puerto/         ServicioDeNegocioProductos (interface: el puerto hacia BL/BLR)
│   ├── EscrituraDeProductos   crear / actualizar / eliminar con deshacer
│   └── LecturaDeProductos     listar / obtener por id con fallback
└── infraestructura/
    ├── web/            ProductoController (/api/products), DTOs (records),
    │                   traductor DTO ↔ dominio, ManejadorErrores (@RestControllerAdvice)
    ├── cliente/        ClienteProductosPrincipal, ClienteProductosReplica
    │                   (implementan el puerto, llevan las anotaciones de Resilience4j),
    │                   TraductorDeErroresHttp (anti-corruption layer), DTOs del servicio de negocio
    └── configuracion/  beans de RestClient con timeout, registro de eventos de reintento
```

- `<paquete-base>`: **propuesta** `ec.edu.ucacue.catalogo`, igual en los tres repos.
- **La lectura previa a PUT y DELETE** usa el método `consultarEstadoActual` del puerto, con reintentos pero **sin** circuit breaker (el circuito es solo para listar y obtener por id).
- **Dos instancias del mismo puerto:** `ServicioDeNegocioProductos` tiene una implementación para el principal y otra para la réplica. Los casos de uso reciben las dos (por ejemplo con `@Qualifier`) y no saben de HTTP.
- **Las anotaciones de Resilience4j van solo en `infraestructura/cliente/`.** Son dos clases porque el principal lleva circuit breaker en las lecturas y la réplica no; los nombres de instancia de Resilience4j son constantes en las anotaciones.
- **Value Objects** como `record` con validación en el constructor compacto. **DTOs** como `record`. El JSON del cliente y el JSON de BL/BLR no son el dominio: se traducen en la frontera.
- **Sin `null` de retorno:** `Optional<Producto>`.
- **Inyección por constructor**, campos `final`.
- Lombok no hace falta. Si se usa, solo `@Slf4j`. Nunca `@Data` ni `@Setter`.
- Logs con SLF4J, en español, con el id del producto cuando exista. Los textos exactos que piden los escenarios están en `docs/escenarios.md`.
- No agregar lo que el enunciado no pide (sin base de datos en el BFF, sin colas, sin eventos, sin CQRS).

## 6. Entregables de este repo (enunciado, sección 9.1)

En `docs/`:

- `arquitectura.drawio`: los tres servicios, puertos, bases H2, escrituras a los dos y lecturas al principal con fallback a la réplica.
- `secuencias.drawio` (dos páginas): secuencia 1 "crear con falla de la réplica" y secuencia 2 "obtener por id con el principal caído" (primero circuito cerrado, después abierto). **Cada flecha de respuesta lleva su código HTTP.**
- `c4.drawio`: nivel 1 (contexto) y nivel 2 (contenedores: BFF, dos servicios de negocio, dos H2, con tecnología y protocolo en cada relación).
- `coleccion.postman_collection.json`: todas las peticiones del contrato y de los escenarios.
- `adr/ADR-001-timeout.md`, `adr/ADR-002-reintentos.md`, `adr/ADR-003-circuit-breaker.md`.

Los diagramas deben coincidir con el código entregado. Si cambia el código, se actualiza el diagrama.

## 7. Tests

- JUnit 5 + AssertJ. Dominio y casos de uso sin Spring, con **fakes** del puerto `ServicioDeNegocioProductos` (una clase de test que simula "réplica caída", "principal responde 404", etc.). Preferir fakes a mocks.
- Nombres que describen la regla: `siLaReplicaFallaAlCrearSeEliminaDelPrincipal()`, `un404DelPrincipalNoVaALaReplica()`.
- Las resiliencias reales (reintentos, circuito) se demuestran con los escenarios E6–E8; opcionalmente con un test de integración con WireMock **(opcional)**.

## 8. Qué no hacer

- No generar el id en BL/BLR ni aceptar uno del cliente.
- No reintentar 4xx. No dejar que un 404 abra el circuito.
- No poner el circuit breaker en las escrituras, en la lectura previa a PUT/DELETE ni en las llamadas a la réplica.
- No devolver 409 desde el BFF: un 409 del principal al crear se responde 503.
- No responder 201 si la réplica falló.
- No atrapar `Exception` genérica ni tragar excepciones.
- No escribir el catálogo de respuestas del informe a mano: se captura de la implementación.
