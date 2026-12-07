# ADR-0002: Search algorithms, heuristic, and metrics

**Status:** Accepted

## Context

The application must show both the fewest-stop route and the minimum-time
route, plus explain how much of the graph each search explores. The three
results must use the same graph, closures, and transfer penalty.

## Decision

Use BFS to minimize edge count, Dijkstra to minimize integer travel seconds,
and A* to minimize the same seconds using the floored haversine distance divided
by configured ride speed. This heuristic is admissible because straight-line
distance cannot exceed ride distance, and transfer walking is slower than the
configured ride speed; it ignores non-negative dwell and transfer penalties.
A* allows improved nodes to be reinserted, preserving optimality despite
integer rounding. Dijkstra and A* must return equal costs. Report each node's
first expansion once, with the destination counted when removed from the
frontier. Search options, including blocked nodes and transfer penalty, are
per request. All searches use deterministic ascending node and neighbor order.

## Alternatives discarded

- Use BFS for time: rejected because it treats every connection as having equal
  cost and therefore optimizes stops, not estimated seconds.
- Use an unverified distance heuristic: rejected because it could overestimate
  and make A* return a non-optimal route.
- Mutate shared edge weights for closures or penalties: rejected because
  concurrent requests need independent options.

## Consequences

BFS runs in O(V + E); Dijkstra and A* use priority queues and have
O((V + E) log V) worst-case behavior. A* may expand fewer stations, but its
runtime and expansion savings depend on the query. `AdmissibilityTest` checks
the heuristic on the imported network, while pair-comparison measurements are
recorded separately in `docs/results/random-pairs.md`.
