import type { RouteResponse, Trunk } from '../api/client';
import StepsList from './StepsList';

interface ResultPanelProps {
  result: RouteResponse;
  language: string;
  algorithmLabel: string;
  trunks: Trunk[];
  labels: {
    heading: string;
    estimatedTime: string;
    stops: string;
    transfers: string;
    explored: string;
    computeTime: string;
    estimateNote: string;
    alreadyThere: string;
    noRoute: string;
    endpointClosed: string;
    steps: string;
    routeDiagram: string;
    transfer: string;
    unknownTrunk: string;
    stationCount: (count: number) => string;
    expand: string;
    collapse: string;
    sameStation: string;
  };
}

function formatDuration(seconds: number, language: string): string {
  if (seconds <= 0) return '0 min';
  const minutes = Math.floor(seconds / 60);
  const remainder = seconds % 60;
  const parts: string[] = [];
  if (minutes > 0) parts.push(`${minutes} min`);
  if (remainder > 0) parts.push(language === 'en' ? `${remainder} sec` : `${remainder} s`);
  return parts.join(' ');
}

function formatComputeTime(microseconds: number, language: string): string {
  if (microseconds < 1000) return `${microseconds} µs`;
  return `${new Intl.NumberFormat(language, { maximumFractionDigits: 2 }).format(microseconds / 1000)} ms`;
}

export default function ResultPanel({ result, language, algorithmLabel, trunks, labels }: ResultPanelProps) {
  const isNoRoute = result.status === 'NO_ROUTE';
  const isEndpointClosed = result.status === 'ENDPOINT_CLOSED';
  const isAlreadyThere = result.status === 'ALREADY_THERE';
  const unavailable = isNoRoute || isEndpointClosed;

  return (
    <section className="result-panel" aria-labelledby="result-title" aria-live="polite">
      <header className="result-panel__heading">
        <div>
          <h2 id="result-title">{labels.heading}</h2>
          <p>{algorithmLabel}</p>
        </div>
        {!unavailable && (
          <strong className="result-panel__duration tabular-nums">{formatDuration(result.totalSeconds, language)}</strong>
        )}
      </header>
      {unavailable ? (
        <p className="result-panel__message" role="status">
          {isEndpointClosed ? labels.endpointClosed : labels.noRoute}
        </p>
      ) : (
        <>
          {isAlreadyThere && <p className="result-panel__message" role="status">{labels.alreadyThere}</p>}
          <dl className="route-metrics">
            <div><dt>{labels.estimatedTime}</dt><dd className="tabular-nums">{formatDuration(result.totalSeconds, language)}</dd></div>
            <div><dt>{labels.stops}</dt><dd className="tabular-nums">{result.stops}</dd></div>
            <div><dt>{labels.transfers}</dt><dd className="tabular-nums">{result.transfers}</dd></div>
            <div><dt>{labels.explored}</dt><dd className="tabular-nums">{result.exploredCount}</dd></div>
            <div><dt>{labels.computeTime}</dt><dd className="tabular-nums">{formatComputeTime(result.computeMicros, language)}</dd></div>
          </dl>
          {result.path.length > 0 && (
            <div className="result-panel__steps">
              <h3>{labels.steps}</h3>
              <StepsList
                key={`${result.algorithm}-${result.path.map((step) => step.stationId).join('-')}`}
                path={result.path}
                trunks={trunks}
                labels={labels}
              />
            </div>
          )}
          <p className="result-panel__estimate-note">{labels.estimateNote}</p>
        </>
      )}
    </section>
  );
}
