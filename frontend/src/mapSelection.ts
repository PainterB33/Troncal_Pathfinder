import type { StationSuggestion } from './api/client';

export type RouteField = 'origin' | 'destination';

export interface MapPickState {
  activeField: RouteField;
  origin: StationSuggestion | null;
  destination: StationSuggestion | null;
}

export interface MapPick {
  field: RouteField;
  station: StationSuggestion;
  nextActiveField: RouteField;
}

export function planMapPick(state: MapPickState, station: { id: number; name: string }): MapPick | null {
  if (state.origin && state.destination) return null;
  const choice = { id: station.id, name: station.name };
  if (state.activeField === 'origin') {
    return {
      field: 'origin',
      station: choice,
      nextActiveField: state.destination ? 'origin' : 'destination',
    };
  }
  return {
    field: 'destination',
    station: choice,
    nextActiveField: state.origin ? 'destination' : 'origin',
  };
}
