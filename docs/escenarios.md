# Escenarios E1 a E10: cómo ejecutarlos y qué capturar

> Fuente: enunciado oficial, sección 5. Cada escenario va en el informe con **la petición, la respuesta completa (código, cabeceras y cuerpo) y la evidencia indicada**.
> Las peticiones están en `docs/coleccion.postman_collection.json` (una carpeta "Escenarios" con E1 a E10).
> Dueños propuestos: E1–E4 Juan Santacruz, E5–E10 Dennis Perez (ver `reparto-equipo.md`).

## Preparación común

1. Levantar en orden: principal (8081), réplica (8082), BFF (8080). Ver README.
2. Tener abiertas las dos consolas H2 (`/h2-console` en 8081 y 8082) y la consola de logs del BFF.
3. Para los escenarios que necesitan un producto existente, crearlo antes con E1 y guardar su `id`.
4. En Postman, mostrar la pestaña **Headers** de la respuesta en cada captura (para `Location` y `X-Data-Source`).

## Tabla resumen

| # | Escenario | Respuesta esperada | Evidencia |
|---|---|---|---|
| E1 | Crear con todo arriba | 201 + `Location` | Las dos consolas H2 con el mismo registro e id |
| E2 | Crear con precio 0 o sin nombre | 400 | Log del BFF: no llamó a ningún servicio de negocio |
| E3 | Réplica apagada, crear | 503 | Log con 3 intentos a la réplica y el deshacer; H2 del principal sin el producto |
| E4 | Réplica apagada, actualizar | 503 | H2 del principal con los valores anteriores |
| E5 | Principal apagado, obtener por id | 200 + `X-Data-Source: replica` | La respuesta con la cabecera |
| E6 | Principal apagado, seguir leyendo | 200 desde réplica, rápido | `/actuator/circuitbreakers` en `OPEN`; tiempo de respuesta sin timeout |
| E7 | Levantar el principal y esperar > 10 s | 200 + `X-Data-Source: principal` | `HALF_OPEN` y luego `CLOSED` |
| E8 | Principal con `app.delay-ms=3000`, obtener por id | 200 + `X-Data-Source: replica` | Log con 3 intentos por timeout y luego la réplica |
| E9 | Obtener un id que no existe | 404, sin réplica | El circuito no registra la llamada como falla |
| E10 | Los dos servicios de negocio apagados, listar | 503 | La respuesta |

## Detalle

### E1 — Crear un producto con todo arriba
- **Petición:** `POST /api/products` con `{"nombre":"Teclado mecánico","descripcion":"Switches rojos","precio":59.90,"stock":25}`.
- **Esperado:** 201, `Location: /api/products/<uuid>`, cuerpo con el `id`.
- **Evidencia:** `SELECT * FROM PRODUCTO` (o el nombre de la tabla) en las dos consolas H2, mostrando el **mismo** id y los mismos valores.

### E2 — Crear con precio 0 o sin nombre
- **Petición:** `POST /api/products` con `"precio": 0` (y otra sin `nombre`).
- **Esperado:** 400, `message` que nombra el campo.
- **Evidencia:** log del BFF con la línea `Validación fallida: ... No se llamó a ningún servicio de negocio`, y **ninguna** línea `Llamando a principal` / `Llamando a replica` para esa petición.

### E3 — Apagar la réplica y crear un producto
- **Preparación:** detener `bl-product-service-replicate`.
- **Petición:** `POST /api/products` con un cuerpo válido.
- **Esperado:** 503, `message: "No se pudo replicar el producto; la operación se revirtió"`.
- **Evidencia:** log del BFF con: el POST al principal OK, **tres** líneas de intento a la réplica (conexión rechazada), la línea de deshacer (`DELETE` en el principal) y el 503. Consola H2 del principal **sin** el producto (buscar por el id que aparece en el log).

### E4 — Apagar la réplica y actualizar un producto
- **Preparación:** con todo arriba, crear un producto (anotar sus valores). Detener la réplica.
- **Petición:** `PUT /api/products/{id}` con valores nuevos.
- **Esperado:** 503.
- **Evidencia:** consola H2 del principal con los **valores anteriores**. Opcional: log del deshacer.

### E5 — Apagar el principal y obtener un producto por id
- **Preparación:** con todo arriba, crear un producto. Detener `bl-product-service`.
- **Petición:** `GET /api/products/{id}`.
- **Esperado:** 200 con el producto y `X-Data-Source: replica`.
- **Nota:** esta primera petición tarda ≈ 1 s (3 intentos con conexión rechazada + esperas) antes de ir a la réplica.

### E6 — Con el principal apagado, seguir llamando a la lectura
- **Petición:** repetir `GET /api/products/{id}` varias veces seguidas (con 2 basta para abrirlo; ver `resiliencia.md`).
- **Evidencia:** `GET /actuator/circuitbreakers` con `principal-lecturas` en `OPEN`. Captura del **tiempo de respuesta** de Postman: con el circuito abierto llega en milisegundos, sin intentos al principal en el log.
- **Consejo:** para que la diferencia se vea, hacer también la prueba con el principal **lento** (`app.delay-ms=3000`): antes de abrirse cada petición tarda ≈ 7 s; abierto, milisegundos.

### E7 — Levantar el principal y esperar más de 10 s
- **Preparación:** venir de E6 con el circuito `OPEN`. Levantar el principal.
- **Pasos:** esperar más de 10 s, consultar `/actuator/circuitbreakers` ⇒ `HALF_OPEN`. Hacer 3 lecturas ⇒ consultar otra vez ⇒ `CLOSED`.
- **Evidencia:** las dos capturas del actuator (o `/actuator/circuitbreakerevents` con las transiciones) y una lectura con `X-Data-Source: principal`.

### E8 — Principal con `app.delay-ms=3000` y obtener un producto
- **Preparación:** levantar el principal con `--app.delay-ms=3000`. Circuito en `CLOSED` (reiniciar el BFF si hace falta).
- **Petición:** `GET /api/products/{id}`.
- **Esperado:** 200 con `X-Data-Source: replica`, tras ≈ 7 s.
- **Evidencia:** log del BFF con 3 intentos al principal que terminan por **timeout** (no conexión rechazada), las esperas de 500 ms y luego la respuesta desde la réplica.

### E9 — Obtener un id que no existe
- **Petición:** `GET /api/products/<uuid-que-no-existe>` (un UUID válido generado a mano).
- **Esperado:** 404 con `X-Data-Source: principal`. Ninguna llamada a la réplica en el log.
- **Evidencia:** `/actuator/circuitbreakers` (o `/actuator/circuitbreakerevents`) antes y después: el número de llamadas fallidas (`failedCalls`) **no aumenta**; la llamada aparece como exitosa.

### E10 — Apagar los dos servicios de negocio y listar
- **Preparación:** detener principal y réplica.
- **Petición:** `GET /api/products`.
- **Esperado:** 503 con el formato de error del contrato.

## Catálogo de respuestas (sección 7 del informe)

Además de los escenarios, el informe pide **cada caso** de la tabla 4.1 del contrato capturado de la implementación: POST (201, 400, 503), GET lista (200, 503), GET por id (200, 404, 503), PUT (200, 400, 404, 503), DELETE (204, 404, 503). Muchos salen de los escenarios; los que no (por ejemplo PUT 400, DELETE 404) se agregan como peticiones sueltas en la colección de Postman.
