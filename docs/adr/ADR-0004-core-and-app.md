# ADR-0004: Separate the algorithm core from the application

**Status:** Accepted

## Context

The routing algorithms need a small, predictable graph representation and
should remain independently testable. Database, HTTP, and import concerns
change for different reasons and should not enter the algorithm module.

## Decision

Use two Maven modules. `pathfinder-core` contains the graph, search options,
results, and BFS, Dijkstra, and A* as plain Java with no runtime dependencies.
`pathfinder-app` depends on core and contains the Spring Boot API, JDBC
persistence, data importer, graph loading, authentication, and configuration.
The app converts request IDs and options into core inputs and maps core results
to API records; core never references Spring or database types.

## Alternatives discarded

- Put the algorithms in Spring services that query PostgreSQL during search:
  rejected because routing would depend on I/O and become harder to test.
- Expose core graph and result classes as API payloads: rejected to keep the
  HTTP contract independent of internal representations.

## Consequences

Core tests can build small graphs without Spring or PostgreSQL, and coverage
can be measured at the module boundary. Import and graph-loading code remains
in the app module even where its parsing logic is framework-independent. The
module structure is defined in [`backend/pom.xml`](../../backend/pom.xml).
