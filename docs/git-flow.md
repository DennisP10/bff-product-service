# Git Flow del equipo (idéntico en los tres repos)

> Aplica a `bff-product-service`, `bl-product-service` y `bl-product-service-replicate`.
> Integrantes: **Dennis Perez** y **Juan Santacruz**. El reparto de qué hace cada uno está en `docs/reparto-equipo.md`.
> Es una **propuesta**: si cambian algo, cámbienlo en los tres repos.

## 1. Ramas

| Rama | Para qué | Quién escribe en ella | Sale de | Se integra en |
|---|---|---|---|---|
| `main` | Lo que se califica. Solo versiones terminadas. | Nadie directo. Solo merges de `release/*` y `hotfix/*`. | — | — |
| `develop` | Integración del trabajo en curso. | Nadie directo. Solo merges de PRs. | `main` (una vez, al inicio) | `release/*` |
| `feature/<area>-<descripcion>` | Una unidad de trabajo del reparto. | Su dueño. | `develop` | `develop` por PR |
| `release/<version>` | Preparar una entrega: ajustes finales, README, versión. | Cualquiera, con PR. | `develop` | `main` y `develop` |
| `hotfix/<descripcion>` | Arreglo urgente sobre lo que ya está en `main`. | Cualquiera, con PR. | `main` | `main` y `develop` |

### Nombres de rama

- Minúsculas, palabras separadas con guion, sin tildes ni ñ.
- `<area>` es la capa o el tema del reparto: `dominio`, `aplicacion`, `persistencia`, `web`, `cliente-http`, `resiliencia`, `escrituras`, `lecturas`, `docs`, `diagramas`.
- Ejemplos: `feature/dominio-value-objects`, `feature/persistencia-h2-archivo`, `feature/escrituras-deshacer-actualizar`, `feature/resiliencia-circuit-breaker`, `feature/docs-adr-003`, `release/1.0.0`, `hotfix/precio-cero-devuelve-201`.

## 2. Ciclo de una feature

1. Actualizar `develop`: `git switch develop && git pull`.
2. Crear la rama: `git switch -c feature/<area>-<descripcion>`.
3. Commits pequeños (ver sección 3). Subir con `git push -u origin feature/...`.
4. Abrir un **Pull Request hacia `develop`**. Título en el mismo formato que los commits.
5. **Revisa el otro integrante.** Nadie aprueba su propio PR. La revisión comprueba, como mínimo:
   - Respeta `docs/contrato.md` (códigos HTTP, campos, cabeceras).
   - Respeta `docs/dominio-producto.md` (reglas y mensajes de 400).
   - Las excepciones están donde dice `docs/excepciones.md`.
   - Tiene tests y pasan (`./gradlew test`).
6. Merge con **"Create a merge commit"** (no "Squash and merge"). Motivo: el squash junta todos los commits en uno solo y GitHub lo atribuye a una persona, lo que deforma el conteo 50/50. El merge commit conserva cada commit con su autor real.
7. Borrar la rama remota después del merge.

## 3. Commits

Formato **Conventional Commits**, en español:

```
<tipo>(<area>): <qué cambia, en presente, minúscula, sin punto final>
```

| Tipo | Cuándo |
|---|---|
| `feat` | Nueva capacidad (endpoint, regla, resiliencia). |
| `fix` | Corrige un comportamiento que contradice el contrato o el dominio. |
| `test` | Solo tests. |
| `refactor` | Cambia estructura sin cambiar comportamiento. |
| `docs` | MDs, ADRs, README, diagramas `.drawio`, colección Postman. |
| `chore` | Gradle, configuración, `.gitignore`. |

Ejemplos:

```
feat(dominio): rechazar precio menor o igual a cero
test(dominio): precio cero produce error de validacion
feat(escrituras): deshacer creacion en principal si la replica falla
feat(resiliencia): configurar circuit breaker de lecturas al principal
fix(lecturas): no hacer fallback cuando el principal responde 404
docs(adr): agregar ADR-002 de reintentos
```

Reglas:

- **Un commit = un cambio con sentido.** Ni "avance" ni "cambios varios". Ni un commit gigante al final.
- **Cada uno commitea su propio trabajo desde su propia máquina y cuenta.** Nada de que uno suba el código del otro.
- Nunca commitear `data/` (archivos H2), `build/`, `.gradle/`, `.idea/` ni `*.iml`. Van en `.gitignore`.

## 4. Identidad de Git (sin esto el 50/50 no se ve)

GitHub atribuye un commit a una cuenta **solo si el email del commit es un email verificado de esa cuenta**. Antes del primer commit, cada uno ejecuta en su máquina:

```
git config --global user.name  "Nombre Apellido"
git config --global user.email "el-email-verificado-en-su-cuenta-de-github"
```

Comprobar con `git log --format='%an <%ae>' -1` después del primer commit. Si GitHub muestra el commit con un avatar gris, el email no coincide.

## 5. Versiones y entrega

- `release/1.0.0` se abre cuando `develop` cumple todos los escenarios E1 a E10. En la release solo se tocan README, versión y arreglos menores.
- Merge de `release/1.0.0` a `main` con PR revisado, y tag `v1.0.0` sobre `main`. Merge de vuelta a `develop`.
- **Lo que se califica es el último commit en `main` antes de la fecha de entrega.** El hash de ese commit va en el informe (sección 2).
- La pestaña *Insights → Contributors* de GitHub cuenta solo los commits de la rama por defecto. Por eso `main` debe ser la rama por defecto y recibir la release **antes** de la fecha.
- Los tres repos deben ser **públicos**.

## 6. Protección de ramas (configurar una vez por repo)

En *Settings → Branches* (o *Rules*) de cada repo, para `main` y `develop`:

- Requerir Pull Request antes de mergear.
- Requerir 1 aprobación.
- Bloquear push directo y force push.

## 7. Comprobar el reparto

En cualquier repo, sobre `main`:

```
git shortlog -sne main
```

Muestra cuántos commits tiene cada autor. El objetivo es que cada integrante quede entre **40 % y 60 %** de los commits de **cada** repo (ver `docs/reparto-equipo.md`). Revisarlo al cerrar cada semana, no al final.
