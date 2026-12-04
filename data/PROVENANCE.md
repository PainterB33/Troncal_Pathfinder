# Data provenance

## Source

Both source files were downloaded on **2026-12-03** from the TransMilenio
open-data portal:

- Dataset page: <https://datosabiertos-transmilenio.hub.arcgis.com/datasets/5365d814bbdd4062a59234eea7d70db7/about>
- Publisher: TRANSMILENIO S.A.
- Portal-wide license notice: CC BY-SA 4.0
- License status of the individual dataset: the dataset page does not provide
  its own license statement. The portal-wide notice is applied conservatively;
  this discrepancy is documented in [LICENSE-DATA.md](LICENSE-DATA.md).

## Original files

The files below are kept as downloaded in `data/raw/`. SHA-256 hashes are
provided to identify these exact source snapshots.

| File | Records | SHA-256 |
|---|---:|---|
| `Estaciones_Troncales_de_TRANSMILENIO.csv` | 152 station rows | `4994467F5138B406546578347B2238CDBCF943F7A9E3BE1D972E729AA3CE223D` |
| `Trazados_Troncales_de_TRANSMILENIO.geojson` | 22 features | `02A90BAE029778D136CADA5E3D48087D32BCDF03F838AD46CA7248239077AFB4` |

The station identifiers (`num_est`) are unique in this snapshot. Every station
`id_trazado` is present in the GeoJSON. The GeoJSON has 17 features with
`tipo_tra = 1` and 5 with `tipo_tra = 2`; the latter are excluded from the
imported network.

## Relevant source fields

The dataset dictionary defines:

- `esta_oper`: current operation situation; `1` means existing infrastructure.
- `eta_oper`: current operation stage; `1` = operational, `2` = operational
  with works, `3` = temporary closure due to works, `4` = temporary closure for
  other reasons.

In the downloaded station snapshot, `esta_oper` is `1` for all 152 rows.
`eta_oper` is `1` for 145 rows and `3` for 7 rows. The seven rows marked `3`
are Tercer Milenio, Calle 45 - American School Way, Calle 19, Calle 76 - San
Felipe, Calle 63, Hospital, and SENA. Codes `2` and `4` are defined by the
dictionary but do not occur in this snapshot.

## Processing and exclusions

The original files are not edited. The planned importer derives the network
from them by:

- excluding stations on trazado `TZ022` and excluding trazados `TZ022` and
  `TZ022A` from the MVP network;
- ignoring trazado features with `tipo_tra = 2`;
- retaining the station name, coordinates, trazado identifier, operational
  stage, and other fields required by the network model; and
- projecting and ordering stations along their trazado, then deriving ride
  connections and estimated distances/times.

When geometry parts have both endpoints matching within 5 m, they are treated
as alternative paths between the same points; the importer keeps the shorter
part and logs the discarded alternative and length difference. For example,
zero-based TZ009 parts 1 and 2 share endpoints; part 2 is retained because it
is about 86.5 m shorter. Gaps greater than 5 m between non-alternative parts
may be bridged in the assembled geometry. Stations are projected only onto
source geometry segments, never onto a bridged segment. If consecutive
stations straddle a bridged gap of at most 100 m, their ride connection uses
the haversine distance between the stations and logs a warning; crossing any
larger bridged gap fails import.

The snapshot contains three station rows on `TZ022`, leaving 149 stations.
`data/network_links.csv` contains the three `tipo_esta = 3` interchanges
confirmed by the dataset dictionary, plus the client-reviewed links that make
the structural graph connected (22 transfers and 4 continuations). This
includes the client-confirmed pedestrian transfer 8002–9004 within the same
source troncal letter. The unselected candidates in
`data/network_links.candidates.csv` are not imported.
Regenerate candidates from the repository root with:

```powershell
mvn -f backend\pom.xml package
java -cp backend\pathfinder-app\target\classes com.troncalpathfinder.importer.NetworkImporterCli generate-link-candidates
```
