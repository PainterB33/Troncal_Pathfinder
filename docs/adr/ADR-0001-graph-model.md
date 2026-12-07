# ADR-0001: Station graph with RIDE and TRANSFER edges

**Status:** Accepted

## Context

The source data assigns each station to one trace, while links between traces
are distinct station-to-station connections. A distance threshold alone cannot
reliably distinguish a transfer from two nearby stations with no connection.

## Decision

Represent each station as one node and each connection as an undirected edge.
`RIDE` edges join consecutive stations along a trace or a curated continuation;
their base weight is estimated travel time. `TRANSFER` edges join reviewed
connections and use walking time plus the transfer penalty at query time.
Ride time is derived from distance, configured ride speed, and dwell time;
transfer walking time uses 1.2 m/s. Weights are positive integer seconds.

## Alternatives discarded

- Infer every connection using geographic proximity: rejected because proximity
  does not establish that passengers can transfer.
- Represent a station separately for every line and add layer-change edges:
  rejected because this network records transfer stations as distinct nodes
  and does not need those extra states.

## Consequences

The standard graph algorithms can run without station-layer state. The query
penalty does not mutate the shared graph. A client-reviewed same-trunk
pedestrian interchange can remain a `TRANSFER` when it connects distinct
traces. See [the graph and weight rules](../../P1-Troncal-Pathfinder-Guia-Desarrollo.md).
