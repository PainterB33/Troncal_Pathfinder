# Architecture

Troncal Pathfinder compares routes through Bogotá's trunk-station network.
The Spring Boot API persists the imported network in PostgreSQL and loads an
immutable graph into memory at startup. A React and Leaflet client calls the
API; in development, Vite proxies `/api` to the API.

```mermaid
flowchart LR
  Browser[Browser: React + Leaflet] -->|/api| API[Spring Boot: pathfinder-app]
  API -->|JdbcClient| DB[(PostgreSQL)]
  API --> Core[pathfinder-core: immutable graph + BFS / Dijkstra / A*]
  Importer[Versioned CSV + GeoJSON + curated links] -->|import at startup or CLI| DB
```

## Decisions

- Stations are graph nodes; `RIDE` and `TRANSFER` are undirected weighted edges ([ADR-0001](docs/adr/ADR-0001-graph-model.md)).
- BFS minimizes edge count; Dijkstra and A* minimize estimated seconds, with an admissible straight-line heuristic for A* ([ADR-0002](docs/adr/ADR-0002-search-algorithms.md)).
- The importer preserves source snapshots and provenance, derives ride edges from trace geometry, and reads reviewed links from a versioned CSV ([ADR-0003](docs/adr/ADR-0003-data-import.md)).
- `pathfinder-core` stays plain Java and dependency-free at runtime; `pathfinder-app` owns Spring, persistence, importing, and HTTP ([ADR-0004](docs/adr/ADR-0004-core-and-app.md)).
- Accounts use an HttpOnly JWT cookie; Docker Compose packages the local database and API ([ADR-0005](docs/adr/ADR-0005-auth-and-deployment.md)).

## Data model

Flyway creates six tables: `dataset_version` records source metadata and a
content hash; `trunk` stores line names and colors; `station` stores source
IDs, names, normalized names, coordinates, trunk, trace, and operating stage;
`connection` stores unique undirected ride or transfer links and distance;
`app_user` stores normalized email, password hash, and language; and
`favorite_route` associates a user with an origin, destination, and algorithm.
Foreign keys and unique constraints keep references and account ownership
consistent. The schema is in
[`V1__schema.sql`](backend/pathfinder-app/src/main/resources/db/migration/V1__schema.sql).

## Route request flow

1. The API validates station IDs, blocked station IDs, algorithm, and transfer
   penalty. It translates blocked stations into a per-request bit set.
2. The selected algorithm searches the in-memory graph. Transfer edges add the
   requested penalty to their base walking time; the graph itself is unchanged.
3. The API maps the resulting path and exploration order to response DTOs and
   reads station names and edge labels from PostgreSQL. Compare requests run all
   three algorithms and check that Dijkstra and A* agree on total cost.
4. The client draws the path, transfer steps, and explored stations.

## Scope and current runtime

The product excludes zonal buses, feeders, schedules, fares, geolocation, and
real-time vehicle data. The imported network is a dated snapshot and its travel
times are estimates. The graph is rebuilt at application startup rather than
updated live. The current `docker-compose.yml` starts PostgreSQL and the API
for local development; the frontend runs separately with Vite. In production
the API is a Render web service, the frontend a Render static site, and
PostgreSQL is hosted on Neon.
