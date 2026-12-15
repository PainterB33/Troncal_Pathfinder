[![CI](https://github.com/PainterB33/Troncal_Pathfinder/actions/workflows/ci.yml/badge.svg)](https://github.com/PainterB33/Troncal_Pathfinder/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

# Español

[English](#english) · [Demo en vivo](https://troncal-pathfinder.onrender.com/)

## Troncal Pathfinder

![Demo de Troncal Pathfinder](docs/demo.gif)

Troncal Pathfinder permite explorar rutas entre estaciones troncales de Bogotá y comparar cómo BFS, Dijkstra y A* encuentran caminos. La red se construye a partir de datos abiertos de TRANSMILENIO S.A.; sus tiempos de viaje son estimaciones. El proyecto también permite visualizar estaciones cerradas y recalcular rutas.

## Inicio rápido

Requisitos: Docker con Docker Compose, Java 21, Maven y Node.js/npm para ejecutar la interfaz web en modo desarrollo.

Desde la raíz del repositorio, inicia la base de datos y la API:

```sh
docker compose up --build
```

La API importa automáticamente los datos incluidos en el repositorio al iniciar con una base vacía. Su comprobación de salud está en <http://localhost:8080/actuator/health>. En este estado del proyecto, Compose no sirve la interfaz web: para verla, inicia Vite en otra terminal:

```sh
cd frontend
npm install
npm run dev
```

Vite mostrará la dirección local de la interfaz en la terminal. Para importar explícitamente el dataset y salir:

```sh
docker compose run --rm api import
```

Para desactivar la importación automática en los siguientes inicios, configura `IMPORT_ON_START=false` en el entorno.

## Algoritmos

- **BFS (búsqueda en anchura)** minimiza la cantidad de aristas o tramos recorridos. Su costo es O(V + E), donde V es el número de estaciones y E el de conexiones. Como no toma en cuenta el peso de los tramos, la ruta con menos paradas no necesariamente tarda menos.
- **Dijkstra** encuentra el camino de menor tiempo estimado con pesos no negativos. Con una cola de prioridad binaria, su complejidad es O((V + E) log V). Es el método de referencia para comparar el costo óptimo.
- **A*** también minimiza el tiempo estimado y usa una heurística admisible basada en la distancia al destino. No sobreestima el costo restante; por eso conserva la optimalidad y puede explorar menos estaciones en esta red. En el peor caso mantiene la complejidad de Dijkstra; el ahorro depende de la consulta.

## Resultados medidos

La tabla se copia del informe generado por `NetworkImporterCli compare-random` en [`docs/results/random-pairs.md`](docs/results/random-pairs.md). Se usaron 100 pares, semilla 42, la red versionada de 149 estaciones y una penalización de transbordo de 300 segundos; los promedios solo incluyen pares con ruta. Los tiempos varían según el equipo.

Sin cierres de estaciones (0 de 100 pares sin ruta):

| Algoritmo | Promedio de estaciones exploradas | Tiempo promedio (µs) |
|---|---:|---:|
| BFS | 71.65 | 11.49 |
| Dijkstra | 69.95 | 21.09 |
| A* | 44.27 | 22.52 |

Con los 7 cierres del dataset (17 de 100 pares sin ruta):

| Algoritmo | Promedio de estaciones exploradas | Tiempo promedio (µs) |
|---|---:|---:|
| BFS | 78.60 | 7.73 |
| Dijkstra | 76.11 | 12.68 |
| A* | 54.13 | 16.96 |

El informe de resultados es la fuente de estas cifras; vuelve a generarlo para obtener mediciones nuevas.

## Arquitectura

```mermaid
flowchart LR
  Browser[ Navegador: React + Leaflet ] -->|HTTP /api| API[Spring Boot API]
  API --> DB[(PostgreSQL)]
  API --> Core[pathfinder-core: grafo + BFS / Dijkstra / A*]
```

La API carga la red desde PostgreSQL y construye el grafo en memoria; los algoritmos no consultan la base de datos. Consulta [`ARCHITECTURE.md`](ARCHITECTURE.md) para el detalle de componentes y decisiones.

## Stack técnico

### Despliegue
- Neon -> Database
- Render (web service) -> Backend
- Render (static site) -> Frontend

### Frontend
- React 19 y TypeScript
- Vite 6
- Leaflet y React Leaflet para el mapa interactivo
- i18next y react-i18next para soporte en español e inglés
- Vitest para pruebas unitarias
- Fetch API con envío de credenciales HTTP

### Backend
- Java 21
- Spring Boot 4.2
- Spring Security y Spring OAuth2 Resource Server
- Spring JDBC
- Maven
- PostgreSQL 16
- Flyway para migraciones de base de datos
- Docker y Docker Compose

El backend está dividido en dos módulos:

- `pathfinder-core`: implementación independiente de Spring de los algoritmos y el modelo del grafo.
- `pathfinder-app`: API HTTP, persistencia, importación de datos y autenticación.

### Arquitectura y patrones
- Controladores y servicios con `JdbcClient`, sin capa de repositorio.
- DTOs con records de Java para la API.
- Grafo inmutable construido al iniciar la aplicación.
- Configuración externa mediante variables de entorno.

### Autenticación JWT
Las cuentas utilizan JWT con Spring Security. Después del registro o inicio de sesión, el backend genera un token firmado con el algoritmo **HS256**:

- Vigencia: 7 días.
- El identificador del usuario se almacena en el claim `subject`.
- El token se envía dentro de una cookie `HttpOnly` llamada `PATHFINDER_SESSION`.
- La cookie usa `SameSite=Lax` y puede habilitar `Secure` en producción.
- Los endpoints públicos siguen disponibles, mientras que las rutas favoritas requieren autenticación.
- El secreto se proporciona mediante `JWT_SECRET`.
- En producción, el secreto debe tener al menos 32 bytes.
- Sin `JWT_SECRET` en desarrollo, la aplicación genera una clave temporal que se pierde al reiniciar.

La autenticación protege la creación, consulta y eliminación de rutas favoritas. Las búsquedas de rutas no necesitan iniciar sesión.

### Infraestructura
- PostgreSQL ejecutado en contenedor.
- API Spring Boot ejecutada en Docker.
- Frontend desarrollado por separado con Vite.
- Volumen persistente para los datos de PostgreSQL.

## Datos y atribución

Datos: **TRANSMILENIO S.A., Portal de Datos Abiertos**. El portal indica licencia **CC BY-SA 4.0**; la página individual del dataset no declara una licencia propia. El proyecto conserva los archivos originales y distribuye los derivados con modificaciones: filtra trazados excluidos, ordena estaciones, cura enlaces y calcula distancias y tiempos estimados. Dataset descargado el **2026-12-03**. Más detalles y la atribución completa: [`data/PROVENANCE.md`](data/PROVENANCE.md) y [`data/LICENSE-DATA.md`](data/LICENSE-DATA.md).

## Pruebas

Desde la raíz, ejecuta las pruebas backend con Maven y las pruebas de interfaz con Vitest:

```sh
mvn -f backend/pom.xml test
cd frontend
npm ci
npm test
```

## Limitaciones

- Los tiempos son estimaciones; la aplicación no incluye horarios, frecuencias ni información en tiempo real.
- El dataset es una instantánea descargada el 2026-12-03; el estado de operación puede haber cambiado.
- El sistema no limita los intentos de inicio de sesión.
- El servicio web todavía no está integrado en Docker Compose.

## Licencias

El código del proyecto está bajo la licencia MIT; consulta [`LICENSE`](LICENSE). Los datos originales y derivados se atribuyen bajo el aviso CC BY-SA 4.0 del portal, con la salvedad descrita en `data/LICENSE-DATA.md`.

---

# English

[Español](#español) · [Live demo](https://troncal-pathfinder.onrender.com/)

## Troncal Pathfinder

![Troncal Pathfinder demo](docs/demo.gif)

Troncal Pathfinder lets you explore routes between Bogotá's trunk stations and compare how BFS, Dijkstra, and A* find paths. The network comes from TRANSMILENIO S.A. open data; travel times are estimates. The project also lets you display closed stations and recalculate routes.

## Quick start

Requirements: Docker with Docker Compose, Java 21, Maven, and Node.js/npm to run the web interface in development mode.

From the repository root, start the database and API:

```sh
docker compose up --build
```

On an empty database, the API automatically imports the dataset checked into this repository. Its health check is at <http://localhost:8080/actuator/health>. In the current project state, Compose does not serve the web interface; to view it, start Vite in another terminal:

```sh
cd frontend
npm install
npm run dev
```

Vite prints the local interface URL in the terminal. To explicitly import the dataset and exit:

```sh
docker compose run --rm api import
```

Set `IMPORT_ON_START=false` in the environment to disable automatic imports on subsequent starts.

## Algorithms

- **BFS (breadth-first search)** minimizes the number of edges or segments. Its cost is O(V + E), where V is the number of stations and E the number of connections. Since it ignores segment weights, the route with the fewest stops may not take the least time.
- **Dijkstra** finds the path with the lowest estimated travel time using non-negative weights. With a binary priority queue, its complexity is O((V + E) log V). It is the reference method for comparing optimal cost.
- **A*** also minimizes estimated travel time and uses an admissible heuristic based on distance to the destination. It never overestimates the remaining cost, preserving optimality, and can explore fewer stations on this network. Its worst-case complexity remains Dijkstra's; savings depend on the query.

## Measured results

This table is copied from the report generated by `NetworkImporterCli compare-random` at [`docs/results/random-pairs.md`](docs/results/random-pairs.md). It uses 100 pairs, seed 42, the versioned 149-station network, and a 300-second transfer penalty; averages only include pairs with a route. Timings vary by machine.

Without station closures (0 of 100 pairs without a route):

| Algorithm | Average stations expanded | Average time (µs) |
|---|---:|---:|
| BFS | 71.65 | 11.49 |
| Dijkstra | 69.95 | 21.09 |
| A* | 44.27 | 22.52 |

With the 7 dataset closures (17 of 100 pairs without a route):

| Algorithm | Average stations expanded | Average time (µs) |
|---|---:|---:|
| BFS | 78.60 | 7.73 |
| Dijkstra | 76.11 | 12.68 |
| A* | 54.13 | 16.96 |

The results report is the source for these figures; regenerate it for new measurements.

## Architecture

```mermaid
flowchart LR
  Browser[ Browser: React + Leaflet ] -->|HTTP /api| API[Spring Boot API]
  API --> DB[(PostgreSQL)]
  API --> Core[pathfinder-core: graph + BFS / Dijkstra / A*]
```

The API loads the network from PostgreSQL and builds the graph in memory; the algorithms do not query the database. See [`ARCHITECTURE.md`](ARCHITECTURE.md) for component details and decisions.

## Technology Stack

### Deployment
- Neon -> Database
- Render (web service) -> Backend
- Render (static site) -> Frontend

### Frontend
- React 19 and TypeScript
- Vite 6
- Leaflet and React Leaflet for the interactive map
- i18next and react-i18next for Spanish and English support
- Vitest for unit testing
- Fetch API with HTTP credentials support

### Backend
- Java 21
- Spring Boot 4.2
- Spring Security and Spring OAuth2 Resource Server
- Spring JDBC
- Maven
- PostgreSQL 16
- Flyway for database migrations
- Docker and Docker Compose

The backend is divided into two modules:

- `pathfinder-core`: Spring-independent implementation of the algorithms and graph model.
- `pathfinder-app`: HTTP API, persistence, data importing, and authentication.

### Architecture and Patterns
- Controllers and services using `JdbcClient`, with no repository layer.
- Java records as DTOs for the API.
- Immutable graph built when the application starts.
- External configuration using environment variables.

### JWT Authentication
Account authentication uses JWT with Spring Security. After registration or login, the backend generates a token signed with **HS256**:

- Lifetime: 7 days.
- The user ID is stored in the `subject` claim.
- The token is delivered through an `HttpOnly` cookie named `PATHFINDER_SESSION`.
- The cookie uses `SameSite=Lax` and can enable `Secure` in production.
- Public endpoints remain accessible, while favorite routes require authentication.
- The signing secret is supplied through `JWT_SECRET`.
- In production, the secret must contain at least 32 bytes.
- Without `JWT_SECRET` during development, the application generates a temporary key that is discarded after restart.

Authentication protects listing, creating, and deleting favorite routes. Route searches do not require sign-in.

### Infrastructure
- PostgreSQL running in a container.
- Spring Boot API running in Docker.
- Frontend developed separately with Vite.
- Persistent volume for PostgreSQL data.

## Data and attribution

Data: **TRANSMILENIO S.A., Open Data Portal**. The portal states a **CC BY-SA 4.0** license; the individual dataset page does not state its own license. The project keeps the original files and distributes derived data with modifications: filtering excluded routes, ordering stations, curating links, and calculating estimated distances and travel times. Dataset downloaded **2026-12-03**. See [`data/PROVENANCE.md`](data/PROVENANCE.md) and [`data/LICENSE-DATA.md`](data/LICENSE-DATA.md) for details and full attribution.

## Tests

From the repository root, run the backend tests with Maven and the frontend tests with Vitest:

```sh
mvn -f backend/pom.xml test
cd frontend
npm ci
npm test
```

## Limitations

- Travel times are estimates; the application does not include schedules, frequencies, or real-time information.
- The dataset is a snapshot downloaded on 2026-12-03; operational status may have changed.
- The system does not rate-limit login attempts.
- The web service has not yet been integrated into Docker Compose.

## Licenses

The project code is licensed under the MIT License; see [`LICENSE`](LICENSE). The original and derived data are attributed under the portal's CC BY-SA 4.0 notice, subject to the caveat documented in `data/LICENSE-DATA.md`.
