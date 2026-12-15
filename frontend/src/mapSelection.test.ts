import { describe, expect, it } from 'vitest';
import { planMapPick, type MapPickState } from './mapSelection';

const stationA = { id: 1, name: 'Estación A' };
const stationB = { id: 2, name: 'Estación B' };

function state(overrides: Partial<MapPickState> = {}): MapPickState {
  return { activeField: 'origin', origin: null, destination: null, ...overrides };
}

describe('planMapPick', () => {
  it('fills origin then destination on two map clicks without touching the fields', () => {
    let current = state();

    const first = planMapPick(current, stationA);
    expect(first).toMatchObject({ field: 'origin', station: stationA, nextActiveField: 'destination' });
    current = { ...current, activeField: first!.nextActiveField, origin: first!.station };

    const second = planMapPick(current, stationB);
    expect(second).toMatchObject({ field: 'destination', station: stationB });
    current = { ...current, activeField: second!.nextActiveField, destination: second!.station };

    expect(current.origin).toEqual(stationA);
    expect(current.destination).toEqual(stationB);
  });

  it('moves the active field to origin when picking destination while origin is empty', () => {
    const pick = planMapPick(state({ activeField: 'destination' }), stationB);
    expect(pick).toMatchObject({ field: 'destination', nextActiveField: 'origin' });
  });

  it('keeps the active field on the filled side when the other endpoint is already set', () => {
    const pick = planMapPick(state({ activeField: 'origin', destination: stationB }), stationA);
    expect(pick).toMatchObject({ field: 'origin', nextActiveField: 'origin' });
  });

  it('ignores map clicks once both endpoints are set', () => {
    expect(planMapPick(state({ origin: stationA, destination: stationB }), stationA)).toBeNull();
  });
});
