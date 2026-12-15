import { useState, type CSSProperties } from 'react';
import type { RouteStep, Trunk } from '../api/client';
import { buildRouteSegments } from './routeSteps';

interface StepsListProps {
  path: RouteStep[];
  trunks: Trunk[];
  labels: {
    routeDiagram: string;
    transfer: string;
    unknownTrunk: string;
    stationCount: (count: number) => string;
    expand: string;
    collapse: string;
    sameStation: string;
    noStop: string;
  };
}

export default function StepsList({ path, trunks, labels }: StepsListProps) {
  const [expanded, setExpanded] = useState<Set<number>>(() => new Set());
  const segments = buildRouteSegments(path);
  const trunkByLetter = new Map(trunks.map((trunk) => [trunk.letter, trunk]));

  if (path.length === 1) {
    return (
      <div className="route-same-station">
        <span className="route-point route-point--large" aria-hidden="true" />
        <strong>{path[0].name}</strong>
        <span>{labels.sameStation}</span>
      </div>
    );
  }

  return (
    <div className="route-diagram" aria-label={labels.routeDiagram}>
      {segments.map((segment, index) => {
        if (segment.kind === 'transfer') {
          return (
            <div className="transfer-segment" key={`transfer-${segment.from.stationId}-${segment.to.stationId}`}>
              <div className="transfer-segment__point" aria-hidden="true"><span /></div>
              <div className="transfer-segment__body">
                <span className="transfer-segment__label">{labels.transfer}</span>
                <strong>{segment.from.name}</strong>
                <span className="transfer-segment__connector" aria-hidden="true" />
                <strong>{segment.to.name}</strong>
              </div>
            </div>
          );
        }

        const [first, ...rest] = segment.stations;
        const last = rest.at(-1) ?? first;
        const intermediate = rest.slice(0, -1);
        const isExpanded = expanded.has(index);
        const trunk = segment.trunkLetter ? trunkByLetter.get(segment.trunkLetter) : undefined;
        const trunkColor = trunk?.color && /^#[\da-f]{6}$/i.test(trunk.color) ? trunk.color : '#52616b';
        const toggleExpanded = () => setExpanded((current) => {
          const next = new Set(current);
          if (next.has(index)) next.delete(index);
          else next.add(index);
          return next;
        });

        return (
          <section className="ride-segment" key={`ride-${first.stationId}-${last.stationId}`} style={{ '--trunk-color': trunkColor } as CSSProperties}>
            <div className="ride-segment__rail" aria-hidden="true" />
            <div className="ride-segment__heading">
              <span className="ride-segment__badge">{segment.trunkLetter ?? labels.unknownTrunk}</span>
              <span>{trunk?.name ?? labels.unknownTrunk}</span>
            </div>
            <div className="ride-segment__stops">
              <div className="ride-stop">
                <span className="route-point" aria-hidden="true" />
                <strong>{first.name}</strong>
                {first.noStop && <span className="ride-stop__no-stop">{labels.noStop}</span>}
              </div>
              {intermediate.length > 0 && (
                <>
                  <button
                    className="ride-stop__toggle"
                    type="button"
                    aria-expanded={isExpanded}
                    aria-label={isExpanded ? labels.collapse : labels.expand}
                    onClick={toggleExpanded}
                  >
                    {isExpanded ? labels.collapse : labels.stationCount(intermediate.length)}
                  </button>
                  {isExpanded && intermediate.map((station) => (
                    <div className="ride-stop ride-stop--intermediate" key={station.stationId}>
                      <span className="route-point route-point--small" aria-hidden="true" />
                      <span>{station.name}</span>
                      {station.noStop && <span className="ride-stop__no-stop">{labels.noStop}</span>}
                    </div>
                  ))}
                </>
              )}
              <div className="ride-stop">
                <span className={`route-point ${last.legToNext === 'TRANSFER' ? 'route-point--transfer' : ''}`} aria-hidden="true" />
                <strong>{last.name}</strong>
                {last.noStop && <span className="ride-stop__no-stop">{labels.noStop}</span>}
              </div>
            </div>
          </section>
        );
      })}
    </div>
  );
}
