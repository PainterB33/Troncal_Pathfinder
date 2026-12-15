import { describe, expect, it } from 'vitest';
import type { RouteStep } from '../api/client';
import { buildRouteSegments } from './routeSteps';

function step(stationId: number, legToNext: RouteStep['legToNext'], trunkLetter: string | null): RouteStep {
  return {
    stationId,
    name: `Station ${stationId}`,
    lat: 4.6 + stationId / 1000,
    lon: -74,
    legToNext,
    trunkLetter,
    noStop: false,
  };
}

describe('buildRouteSegments', () => {
  it('groups consecutive rides by trunk and keeps transfers between stations', () => {
    const path = [
      step(1, 'RIDE', 'A'),
      step(2, 'RIDE', 'A'),
      step(3, 'TRANSFER', null),
      step(4, 'RIDE', 'B'),
      step(5, null, null),
    ];

    expect(buildRouteSegments(path)).toEqual([
      { kind: 'ride', trunkLetter: 'A', stations: path.slice(0, 3) },
      { kind: 'transfer', from: path[2], to: path[3] },
      { kind: 'ride', trunkLetter: 'B', stations: path.slice(3) },
    ]);
  });

  it('starts a new colored segment when a ride changes trunk', () => {
    const path = [step(10, 'RIDE', 'A'), step(11, 'RIDE', 'B'), step(12, null, null)];

    expect(buildRouteSegments(path)).toEqual([
      { kind: 'ride', trunkLetter: 'A', stations: path.slice(0, 2) },
      { kind: 'ride', trunkLetter: 'B', stations: path.slice(1) },
    ]);
  });

  it('returns no segments for an empty or already-there path', () => {
    expect(buildRouteSegments([])).toEqual([]);
    expect(buildRouteSegments([step(1, null, null)])).toEqual([]);
  });
});
