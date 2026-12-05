import type { RouteStep } from '../api/client';

export type RouteSegment =
  | { kind: 'ride'; trunkLetter: string | null; stations: RouteStep[] }
  | { kind: 'transfer'; from: RouteStep; to: RouteStep };

export function buildRouteSegments(path: RouteStep[]): RouteSegment[] {
  const segments: RouteSegment[] = [];
  let index = 0;

  while (index < path.length - 1) {
    const current = path[index];
    const next = path[index + 1];

    if (current.legToNext === 'TRANSFER') {
      segments.push({ kind: 'transfer', from: current, to: next });
      index += 1;
      continue;
    }

    if (current.legToNext !== 'RIDE') {
      index += 1;
      continue;
    }

    const trunkLetter = current.trunkLetter;
    const stations = [current];
    while (index < path.length - 1
      && path[index].legToNext === 'RIDE'
      && path[index].trunkLetter === trunkLetter) {
      stations.push(path[index + 1]);
      index += 1;
    }
    segments.push({ kind: 'ride', trunkLetter, stations });
  }

  return segments;
}
