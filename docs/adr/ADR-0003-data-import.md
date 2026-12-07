# ADR-0003: Data sources, import, curated links, and licensing

**Status:** Accepted

## Context

The network is derived from a station CSV and trace GeoJSON published by
TRANSMILENIO S.A. Trace geometries can contain unordered parts, small gaps, and
alternative paths. The source files do not define all passenger connections;
the individual dataset pages do not state a license, while the open-data portal
provides a CC BY-SA 4.0 notice.

## Decision

Keep the downloaded source files in `data/raw/` and record their dates, hashes,
source, license notice, ambiguity, and transformations in provenance files.
The importer stitches and orders trace geometry, projects stations onto their
trace, and derives `RIDE` distances from along-trace distance. It handles
matching geometry alternatives deterministically, avoids projecting onto
bridged gaps, and rejects rides that cross a bridged gap over 100 m. Exclude
traces `TZ022` and `TZ022A` and features marked as traces without stations.
Read reviewed inter-trace links from the versioned `data/network_links.csv`;
do not infer connections by distance alone. Import idempotently, recording a
dataset version by source-content hash. Apply the portal's CC BY-SA 4.0 notice
conservatively to derived data and clearly describe modifications and the
license ambiguity.

## Alternatives discarded

- Concatenate every GeoJSON part in file order: rejected because parts can be
  unordered and alternatives can create false detours.
- Guess links using a proximity threshold: rejected because nearby stations do
  not necessarily form a transfer.
- Rely on a live network source at startup: rejected because the checked-in
  snapshots make imports reproducible and do not require network access.

## Consequences

Imports are reproducible and can fail early on geometry or connectivity
problems. New data requires updating the source snapshots, provenance, curated
links, and measured results. Source attribution and the license caveat remain
visible in [`data/LICENSE-DATA.md`](../../data/LICENSE-DATA.md) and
[`data/PROVENANCE.md`](../../data/PROVENANCE.md).
