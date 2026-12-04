# ADR-0003: Data import and source geometry

**Status:** Accepted

## Context

The network is derived from the TransMilenio open-data station CSV and trazado
GeoJSON. MultiLineString parts may be unordered, may contain gaps, and may
include alternative geometries joining the same endpoints. Station links
between different trazados are curated separately because proximity alone
cannot establish a transfer or continuation.

## Decision

Preserve the downloaded source files and record their provenance, hashes,
license notice, and transformations. Project station and geometry coordinates
to local meters, order stations by their projection along the stitched
geometry, and derive ride distances from the resulting arc lengths.

For geometry alternatives whose two endpoints match within 5 m, retain the
shortest path and log each discarded part and its length difference. Keep
bridging genuine gaps between non-alternative parts for geometric ordering,
but never project a station onto a bridged segment. If a ride between
consecutive stations crosses a bridged gap of at most 100 m, use the haversine
distance between the stations and log a warning. A ride crossing a larger
bridged gap fails import.
Curated cross-trace links are reviewed and stored separately in
`data/network_links.csv`.

Transfers normally connect different troncales. A client-confirmed pedestrian
transfer between distinct trazados remains a `TRANSFER` even if both source
records share a troncal letter; the reviewed Portal Tunal (8002)–Santa Lucía
(9004) link is this explicit case. Links are never inferred from proximity
alone.

## Alternatives considered

- Concatenate every MultiLineString part: rejected because alternatives become
  false detours and gaps can create invented station-to-station distances.
- Infer cross-trace links from distance alone: rejected because nearby
  stations do not necessarily represent transfers or continuations.

## Consequences

The shorter of equivalent geometry alternatives is deterministic and
reproducible. Small source gaps may be represented as short RIDE continuations
using station-to-station haversine distance; larger gaps remain explicit
import failures. Data attribution and modification details are recorded in
`data/LICENSE-DATA.md` and `data/PROVENANCE.md`.
