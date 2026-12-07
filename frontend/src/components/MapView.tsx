import { useEffect, useMemo, useState } from 'react';
import { Fragment } from 'react';
import L, { type LatLngBoundsExpression, type LatLngExpression } from 'leaflet';
import { MapContainer, Marker, Pane, Polyline, Popup, TileLayer, useMap, useMapEvents } from 'react-leaflet';
import type { NetworkEdge, NetworkResponse, NetworkStation, RouteResponse } from '../api/client';

interface MapViewProps {
  network: NetworkResponse | null;
  route: RouteResponse | null;
  originStationId: number | null;
  destinationStationId: number | null;
  exploredStationIds: number[];
  closedStationIds: number[];
  manualClosedStationIds: number[];
  onToggleStationClosure?: (stationId: number) => void;
  respectDatasetClosures: boolean;
  loading: boolean;
  error: boolean;
  tileUrl?: string;
  onStationSelect?: (station: NetworkStation) => void;
  labels: {
    mapLabel: string;
    loading: string;
    error: string;
    empty: string;
    transfers: string;
    closedLabel: string;
    worksLegend: string;
    worksOpen: string;
    worksClosed: string;
    temporaryClosure: string;
    stationStatus: string;
    closeStation: string;
    reopenStation: string;
    restoreDatasetState: string;
    manualClosure: string;
    datasetClosureIgnored: string;
    exploredLegend: string;
    originLegend: string;
    destinationLegend: string;
    selectedRouteLegend: string;
  };
}

const FALLBACK_CENTER: LatLngExpression = [4.65, -74.1];
const FALLBACK_TILE_URL = 'https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png';

function isHexColor(value: string): boolean {
  return /^#[\da-f]{6}$/i.test(value);
}

function contrastText(color: string): string {
  if (!isHexColor(color)) return '#ffffff';
  const channels = [1, 3, 5].map((offset) => Number.parseInt(color.slice(offset, offset + 2), 16) / 255);
  const [red, green, blue] = channels.map((channel) => channel <= 0.04045
    ? channel / 12.92
    : ((channel + 0.055) / 1.055) ** 2.4);
  const luminance = 0.2126 * red + 0.7152 * green + 0.0722 * blue;
  const whiteContrast = 1.05 / (luminance + 0.05);
  const darkLuminance = 0.018;
  const darkContrast = (luminance + 0.05) / (darkLuminance + 0.05);
  return darkContrast > whiteContrast ? '#19252d' : '#ffffff';
}

function stationIcon(
  station: NetworkStation,
  zoom: number,
  isClosed: boolean,
  datasetClosureIgnored: boolean,
  explored: boolean,
  endpoint: 'origin' | 'destination' | null,
): L.DivIcon {
  const showBadge = zoom >= 14;
  const baseSize = zoom <= 13 ? 8 : zoom <= 15 ? 24 : 30;
  const size = endpoint ? Math.max(baseSize, 18) : baseSize;
  const color = isHexColor(station.trunk.color) ? station.trunk.color : '#52616b';
  const letter = station.trunk.letter.replace(/[&<>"']/g, '').slice(0, 2) || '?';
  const closed = isClosed;
  const underWorks = station.operatingStage === 2;
  const classNames = [
    'station-marker',
    closed ? 'station-marker--closed' : '',
    underWorks && !closed ? 'station-marker--works' : '',
    datasetClosureIgnored ? 'station-marker--dataset-open' : '',
    explored ? 'station-marker--explored' : '',
    endpoint ? `station-marker--${endpoint}` : '',
  ]
    .filter(Boolean).join(' ');

  return L.divIcon({
    className: 'station-marker-icon',
    html: `<span class="${classNames}${showBadge ? ' station-marker--labeled' : ' station-marker--dot'}" style="--trunk-color:${color};--trunk-ink:${contrastText(color)};--marker-size:${size}px"><span>${showBadge ? letter : ''}</span></span>`,
    iconSize: [size, size],
    iconAnchor: [size / 2, size / 2],
    popupAnchor: [0, -size / 2],
  });
}

function NetworkBounds({ stations }: { stations: NetworkStation[] }) {
  const map = useMap();

  useEffect(() => {
    if (stations.length === 0) return;
    const bounds: LatLngBoundsExpression = stations.map((station) => [station.lat, station.lon]);
    map.fitBounds(bounds, { padding: [28, 28], maxZoom: 12 });
  }, [map, stations]);

  return null;
}

function RouteBounds({ path }: { path: RouteResponse['path'] }) {
  const map = useMap();

  useEffect(() => {
    if (path.length === 1) {
      map.setView([path[0].lat, path[0].lon], Math.max(map.getZoom(), 13));
    } else if (path.length > 1) {
      const bounds: LatLngBoundsExpression = path.map((step) => [step.lat, step.lon]);
      map.fitBounds(bounds, { padding: [52, 52], maxZoom: 15 });
    }
  }, [map, path]);

  return null;
}

function ZoomScale({ onChange }: { onChange: (zoom: number) => void }) {
  const map = useMapEvents({ zoomend: () => onChange(map.getZoom()) });
  useEffect(() => onChange(map.getZoom()), [map, onChange]);
  return null;
}

function edgeColor(edge: NetworkEdge, trunks: Map<string, string>): string {
  if (edge.kind === 'TRANSFER') return '#58666d';
  const color = edge.trunk ? trunks.get(edge.trunk) : undefined;
  return color && isHexColor(color) ? color : '#52616b';
}

export default function MapView({
  network,
  route,
  originStationId,
  destinationStationId,
  exploredStationIds,
  closedStationIds,
  manualClosedStationIds,
  onToggleStationClosure,
  respectDatasetClosures,
  loading,
  error,
  tileUrl,
  onStationSelect,
  labels,
}: MapViewProps) {
  const [zoom, setZoom] = useState(11);
  const stations = network?.stations ?? [];
  const stationById = useMemo(() => new Map(stations.map((station) => [station.id, station])), [stations]);
  const trunkColors = useMemo(
    () => new Map(stations.map((station) => [station.trunk.letter, station.trunk.color])),
    [stations],
  );
  const trunks = useMemo(() => {
    const unique = new Map<string, { letter: string; name: string; color: string }>();
    for (const station of stations) unique.set(station.trunk.letter, station.trunk);
    return [...unique.values()].sort((a, b) => a.letter.localeCompare(b.letter, 'es'));
  }, [stations]);
  const routePath = route && (route.status === 'OK' || route.status === 'ALREADY_THERE') ? route.path : [];
  const originId = routePath[0]?.stationId ?? originStationId;
  const destinationId = routePath[routePath.length - 1]?.stationId ?? destinationStationId;
  const closedIds = useMemo(() => new Set(closedStationIds), [closedStationIds]);
  const manualClosedIds = useMemo(() => new Set(manualClosedStationIds), [manualClosedStationIds]);
  const exploredIds = useMemo(() => new Set(exploredStationIds), [exploredStationIds]);
  const resolvedTileUrl = tileUrl || import.meta.env.VITE_TILE_URL || FALLBACK_TILE_URL;

  return (
    <div className="map-view">
      {loading && <p className="map-status" role="status">{labels.loading}</p>}
      {error && <p className="map-status map-status--error" role="status">{labels.error}</p>}
      {!loading && !error && stations.length === 0 && <p className="map-status" role="status">{labels.empty}</p>}
      <div className="leaflet-map" role="region" aria-label={labels.mapLabel}>
        <MapContainer center={FALLBACK_CENTER} zoom={11} minZoom={9} maxZoom={18} scrollWheelZoom>
          <TileLayer
            attribution={'&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'}
            url={resolvedTileUrl}
            maxZoom={19}
          />
          <NetworkBounds stations={stations} />
          <RouteBounds path={routePath} />
          <ZoomScale onChange={setZoom} />
          <Pane name="network-edges" style={{ zIndex: 410 }}>
            {network?.edges.map((edge) => {
              const from = stationById.get(edge.from);
              const to = stationById.get(edge.to);
              if (!from || !to) return null;
              const positions: LatLngExpression[] = [[from.lat, from.lon], [to.lat, to.lon]];
              const transfer = edge.kind === 'TRANSFER';
              return (
                <Polyline
                  key={`${edge.from}-${edge.to}-${edge.kind}`}
                  positions={positions}
                  pathOptions={{
                    color: edgeColor(edge, trunkColors),
                    weight: transfer ? 2.5 : 4,
                    opacity: transfer ? 0.78 : 0.9,
                    dashArray: transfer ? '5 7' : undefined,
                    lineCap: 'round',
                  }}
                />
              );
            })}
          </Pane>
          <Pane name="selected-route" style={{ zIndex: 500 }}>
            {routePath.slice(0, -1).map((step, index) => {
              const next = routePath[index + 1];
              const transfer = step.legToNext === 'TRANSFER';
              const routeColor = transfer
                ? '#19252d'
                : step.trunkLetter && isHexColor(trunkColors.get(step.trunkLetter) ?? '')
                  ? trunkColors.get(step.trunkLetter)!
                  : '#52616b';
              return (
                <Fragment key={`${step.stationId}-${next.stationId}`}>
                  <Polyline
                    positions={[[step.lat, step.lon], [next.lat, next.lon]]}
                    pathOptions={{ color: '#19252d', weight: 14, opacity: 0.9, lineCap: 'round' }}
                  />
                  <Polyline
                    positions={[[step.lat, step.lon], [next.lat, next.lon]]}
                    pathOptions={{ color: '#f5c84b', weight: 10, opacity: 1, lineCap: 'round' }}
                  />
                  <Polyline
                    positions={[[step.lat, step.lon], [next.lat, next.lon]]}
                    pathOptions={{
                      color: routeColor,
                      weight: transfer ? 3 : 4,
                      opacity: 1,
                      dashArray: transfer ? '5 7' : undefined,
                      lineCap: 'round',
                    }}
                  />
                </Fragment>
              );
            })}
          </Pane>
          {stations.map((station) => (
            (() => {
              const isClosed = closedIds.has(station.id);
              const manuallyClosed = manualClosedIds.has(station.id);
              const datasetClosureIgnored = station.closedByDataset && !isClosed;
              const datasetClosureApplied = station.closedByDataset && isClosed && !manuallyClosed;
              return (
                <Marker
                  key={station.id}
                  position={[station.lat, station.lon]}
                  icon={stationIcon(
                    station,
                    zoom,
                    isClosed,
                    datasetClosureIgnored,
                    exploredIds.has(station.id),
                    station.id === originId ? 'origin' : station.id === destinationId ? 'destination' : null,
                  )}
                  title={station.name}
                  alt={`${station.trunk.letter}: ${station.name}`}
                  eventHandlers={{ click: () => onStationSelect?.(station) }}
                >
                  <Popup>
                    <div className="station-popup">
                      <span className="station-popup__trunk" style={{ backgroundColor: isHexColor(station.trunk.color) ? station.trunk.color : '#52616b', color: contrastText(station.trunk.color) }}>
                        {station.trunk.letter}
                      </span>
                      <div className="station-popup__details">
                        <strong>{station.name}</strong>
                        <span>{station.trunk.name}</span>
                        {manuallyClosed && <span className="station-popup__status">{labels.manualClosure}</span>}
                        {datasetClosureApplied && station.operatingStage === 3 && <span className="station-popup__status">{labels.worksClosed}</span>}
                        {datasetClosureApplied && station.operatingStage === 4 && <span className="station-popup__status">{labels.temporaryClosure}</span>}
                        {datasetClosureIgnored && <span className="station-popup__status">{labels.datasetClosureIgnored}</span>}
                        {!isClosed && station.operatingStage === 2 && <span className="station-popup__status">{labels.worksOpen}</span>}
                        {manuallyClosed ? (
                          <button className="station-popup__action" type="button" onClick={() => onToggleStationClosure?.(station.id)}>
                            {station.closedByDataset && respectDatasetClosures ? labels.restoreDatasetState : labels.reopenStation}
                          </button>
                        ) : !datasetClosureApplied ? (
                          <button className="station-popup__action" type="button" onClick={() => onToggleStationClosure?.(station.id)}>{labels.closeStation}</button>
                        ) : null}
                      </div>
                    </div>
                  </Popup>
                </Marker>
              );
            })()
          ))}
        </MapContainer>
      </div>
      {trunks.length > 0 && (
        <div className="network-legend" aria-label={labels.stationStatus}>
          {trunks.map((trunk) => (
            <span className="network-legend__item" key={trunk.letter}>
              <span className="network-legend__badge" style={{ backgroundColor: isHexColor(trunk.color) ? trunk.color : '#52616b', color: contrastText(trunk.color) }}>{trunk.letter}</span>
              <span>{trunk.name}</span>
            </span>
          ))}
          <span className="network-legend__item network-legend__transfer">
            <span className="network-legend__transfer-line" aria-hidden="true" />{labels.transfers}
          </span>
          <span className="network-legend__item">
            <span className="network-legend__closed-swatch" aria-hidden="true" />{labels.closedLabel}
          </span>
          <span className="network-legend__item">
            <span className="network-legend__works-swatch" aria-hidden="true" />{labels.worksLegend}
          </span>
          <span className="network-legend__item">
            <span className="network-legend__dataset-open" aria-hidden="true" />{labels.datasetClosureIgnored}
          </span>
          <span className="network-legend__item">
            <span className="network-legend__explored" aria-hidden="true" />{labels.exploredLegend}
          </span>
          <span className="network-legend__item">
            <span className="network-legend__origin" aria-hidden="true" />{labels.originLegend}
          </span>
          <span className="network-legend__item">
            <span className="network-legend__destination" aria-hidden="true" />{labels.destinationLegend}
          </span>
          {routePath.length > 1 && (
            <span className="network-legend__item">
              <span className="network-legend__selected-route" aria-hidden="true" />{labels.selectedRouteLegend}
            </span>
          )}
        </div>
      )}
    </div>
  );
}
