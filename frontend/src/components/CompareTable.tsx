import type { RouteResponse } from '../api/client';

interface CompareTableProps {
  results: RouteResponse[];
  selectedAlgorithm: string;
  language: string;
  onSelect: (result: RouteResponse) => void;
  labels: {
    heading: string;
    algorithm: string;
    time: string;
    stops: string;
    transfers: string;
    explored: string;
    compute: string;
    selected: string;
    choose: string;
    algorithmName: (algorithm: string) => string;
  };
}

function formatDuration(seconds: number, language: string): string {
  if (seconds <= 0) return '0 min';
  const minutes = Math.floor(seconds / 60);
  const remainder = seconds % 60;
  return [minutes ? `${minutes} min` : '', remainder ? `${remainder} ${language === 'en' ? 'sec' : 's'}` : '']
    .filter(Boolean).join(' ');
}

export default function CompareTable({ results, selectedAlgorithm, language, onSelect, labels }: CompareTableProps) {
  return (
    <section className="compare-panel" aria-labelledby="compare-title">
      <h2 id="compare-title">{labels.heading}</h2>
      <div className="compare-table-wrap">
        <table className="compare-table">
          <thead><tr>
            <th scope="col">{labels.algorithm}</th>
            <th scope="col">{labels.time}</th>
            <th scope="col">{labels.stops}</th>
            <th scope="col">{labels.transfers}</th>
            <th scope="col">{labels.explored}</th>
            <th scope="col">{labels.compute}</th>
          </tr></thead>
          <tbody>{results.map((result) => {
            const selected = result.algorithm === selectedAlgorithm;
            return (
              <tr key={result.algorithm} className={selected ? 'compare-table__selected' : undefined}>
                <th scope="row">
                  <button type="button" className="compare-table__select" aria-pressed={selected} onClick={() => onSelect(result)}>
                    {labels.algorithmName(result.algorithm)}
                  </button>
                  <span className="sr-only">{selected ? labels.selected : labels.choose}</span>
                </th>
                <td className="tabular-nums">{result.status === 'OK' || result.status === 'ALREADY_THERE' ? formatDuration(result.totalSeconds, language) : '—'}</td>
                <td className="tabular-nums">{result.status === 'OK' || result.status === 'ALREADY_THERE' ? result.stops : '—'}</td>
                <td className="tabular-nums">{result.status === 'OK' || result.status === 'ALREADY_THERE' ? result.transfers : '—'}</td>
                <td className="tabular-nums">{result.exploredCount}</td>
                <td className="tabular-nums">{result.computeMicros < 1000 ? `${result.computeMicros} µs` : `${new Intl.NumberFormat(language, { maximumFractionDigits: 2 }).format(result.computeMicros / 1000)} ms`}</td>
              </tr>
            );
          })}</tbody>
        </table>
      </div>
    </section>
  );
}
