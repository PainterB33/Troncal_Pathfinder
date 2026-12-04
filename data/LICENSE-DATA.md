# Data license and attribution

The TransMilenio open-data portal states that datasets published within the
portal are covered by the **Creative Commons Attribution-ShareAlike 4.0
International (CC BY-SA 4.0)** license:

- License: <https://creativecommons.org/licenses/by-sa/4.0/>
- Source: <https://datosabiertos-transmilenio.hub.arcgis.com/>
- Dataset: <https://datosabiertos-transmilenio.hub.arcgis.com/datasets/5365d814bbdd4062a59234eea7d70db7/about>
- Attribution: **TRANSMILENIO S.A., Portal de Datos Abiertos**

The individual dataset page does not state a license of its own. This project
therefore follows the portal-wide CC BY-SA 4.0 notice conservatively and records
the ambiguity rather than implying that the dataset page independently
confirms the license. This is a provenance notice, not legal advice.

The original CSV and GeoJSON are preserved under `data/raw/`. Derived data,
including the filtered station network, curated links, and estimated
distances/times, is modified from the source and is intended to be distributed
under CC BY-SA 4.0. The source is credited to TRANSMILENIO S.A.; modifications
include filtering out excluded trazados, ordering stations along trazado
geometries, curating connections, and deriving estimated distances and travel
times. Travel times are estimates, not official schedules.

Suggested attribution:

> Data: TRANSMILENIO S.A., Open Data Portal (CC BY-SA 4.0). Modified: filtered
> and derived network, curated links, and estimated distances and travel times.
