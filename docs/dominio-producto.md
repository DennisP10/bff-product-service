# Dominio: Producto (idéntico en los tres repos)

> **Fuente de verdad:** enunciado oficial, sección 2 ("El producto").
> Este archivo es **el mismo** en los tres repos. El BFF y los dos servicios de negocio aplican **las mismas reglas**: el BFF valida primero (Fail Fast, 400 sin llamar a nadie) y los servicios de negocio validan otra vez (defensa en profundidad), porque un servicio no debe confiar en que siempre lo llamará un cliente correcto.

## 1. Lenguaje del dominio

| Término | Significado |
|---|---|
| **Producto** | Ítem del catálogo. Es la única entidad del sistema. |
| **Principal** | `bl-product-service`. Base de datos de la que se lee. |
| **Réplica** | `bl-product-service-replicate`. Recibe todas las escrituras; solo se lee cuando falla el principal. |
| **Replicar** | Escribir en la réplica lo que ya se escribió en el principal. |
| **Deshacer** | Devolver el principal a como estaba antes, cuando la réplica falló. |
| **Fuente de datos** | De dónde salió una lectura: `principal` o `replica`. |
| **Inconsistencia** | El deshacer falló y el dato quedó en una base y no en la otra. |

Estos nombres se usan en clases, métodos, logs y commits. Ver la sección 4.

## 2. Campos y reglas

| Campo | Tipo JSON | Tipo Java sugerido | Regla | Si no se cumple |
|---|---|---|---|---|
| `id` | texto (UUID) | `ProductoId` (record sobre `UUID`) | Lo genera el BFF al crear. Igual en las dos bases. Ningún servicio de negocio genera ids. | BL/BLR: falta o no es UUID ⇒ 400 |
| `nombre` | texto | `Nombre` (record sobre `String`) | Obligatorio, de 1 a 100 caracteres. | 400 |
| `descripcion` | texto | `Descripcion` (record sobre `String`) | Opcional, máximo 500 caracteres. | 400 si pasa de 500 |
| `precio` | número decimal | `Precio` (record sobre `BigDecimal`) | Obligatorio, **mayor que 0** (0 es inválido), con 2 decimales. | 400 |
| `stock` | número entero | `Stock` (record sobre `int`) | Obligatorio, mayor o igual a 0. | 400 |

### Interpretaciones del equipo (cambiar en los tres repos si se decide otra cosa)

- **Nombre en blanco:** `"   "` se trata como faltante ⇒ 400. Se recorta (`strip()`) antes de medir la longitud.
- **Descripción ausente:** `null` o ausente es válido. Se guarda como ausente; en el JSON de salida sale `null` **(interpretación)**. Una cadena vacía `""` se trata igual que ausente.
- **Precio con más de 2 decimales:** `59.999` ⇒ 400 (no se redondea en silencio). `59.9` es válido y se normaliza a `59.90` (escala 2).
- **Precio en texto:** `"precio": "abc"` o un JSON mal formado ⇒ 400, con el formato de error del contrato.
- **Stock decimal:** `"stock": 2.5` ⇒ 400.
- **Campos desconocidos** en el JSON se ignoran.

## 3. Mensajes de 400 (uno por regla)

El `message` del error nombra el campo. Si hay varios errores, basta con informar el primero que se detecta **(interpretación)**.

| Situación | `message` sugerido |
|---|---|
| Falta `nombre` o está en blanco | `El campo 'nombre' es obligatorio` |
| `nombre` > 100 caracteres | `El campo 'nombre' debe tener entre 1 y 100 caracteres` |
| `descripcion` > 500 caracteres | `El campo 'descripcion' admite como máximo 500 caracteres` |
| Falta `precio` | `El campo 'precio' es obligatorio` |
| `precio` ≤ 0 | `El campo 'precio' debe ser mayor que 0` |
| `precio` con más de 2 decimales | `El campo 'precio' admite como máximo 2 decimales` |
| Falta `stock` | `El campo 'stock' es obligatorio` |
| `stock` < 0 | `El campo 'stock' debe ser mayor o igual a 0` |
| (BL/BLR) Falta `id` o no es UUID | `El campo 'id' es obligatorio y debe ser un UUID` |
| JSON ilegible o tipo incorrecto | `El cuerpo de la petición no es un producto válido` |

## 4. Cómo se modela en código (los tres repos)

- **Value Objects, no primitivos.** Cada campo es un `record` de Java con validación en su constructor compacto. Un `Precio` inválido no se puede construir, así que un `Producto` inválido tampoco.
- **`Producto`** es un `record` (o clase inmutable) compuesto por `ProductoId`, `Nombre`, `Descripcion` (opcional), `Precio` y `Stock`. Sin setters. "Actualizar" crea un `Producto` nuevo con el mismo id.
- **Igualdad de datos:** comparar `precio` con `compareTo`, no con `equals`, si no se normaliza la escala: para `BigDecimal`, `59.9` y `59.90` no son `equals`. Normalizar a escala 2 en el constructor de `Precio` evita el problema y deja que `equals` del record funcione.
- **Los DTOs de entrada no son el dominio.** El JSON llega a un record DTO con tipos "anchos" (por ejemplo `BigDecimal precio`, `Integer stock`, que pueden venir `null`), y se traduce al dominio en la frontera. Así un campo faltante llega como `null` al traductor y se convierte en el 400 correcto, en vez de un `0` por defecto.
- **Las entidades JPA (solo BL y BLR) no salen de la capa de persistencia.** Se traducen a `Producto` con un mapper.

## 5. Ejemplos de cuerpos

Válido (BFF, sin id):

```json
{ "nombre": "Mouse", "descripcion": null, "precio": 15.50, "stock": 0 }
```

Inválidos (todos 400):

```json
{ "descripcion": "sin nombre", "precio": 10, "stock": 1 }
{ "nombre": "Mouse", "precio": 0, "stock": 1 }
{ "nombre": "Mouse", "precio": -3, "stock": 1 }
{ "nombre": "Mouse", "precio": 10, "stock": -1 }
{ "nombre": "Mouse", "precio": 10 }
```
