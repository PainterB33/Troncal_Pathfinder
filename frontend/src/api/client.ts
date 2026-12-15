export class ApiError extends Error {
  constructor(message: string, readonly status: number, readonly code?: string) {
    super(message);
    this.name = 'ApiError';
  }
}

const API_BASE = (import.meta.env.VITE_API_URL ?? '').replace(/\/+$/, '');

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const url = `${API_BASE}${path}`;
  const response = await fetch(url, {
    ...init,
    credentials: 'include',
    headers: { Accept: 'application/json', ...init?.headers },
  });

  if (!response.ok) {
    const detail = await response.json().catch(() => null) as { detail?: string; title?: string; code?: string } | null;
    throw new ApiError(detail?.detail ?? detail?.title ?? `Request failed (${response.status})`, response.status, detail?.code);
  }
  if (response.status === 204) return undefined as T;
  return response.json() as Promise<T>;
}

export interface StationSuggestion { id: number; name: string }
export interface Trunk { letter: string; name: string; color: string }
export interface NetworkStation {
  id: number; name: string; lat: number; lon: number; trunk: Trunk;
  operatingStage: number; closedByDataset: boolean;
}
export interface NetworkEdge { from: number; to: number; kind: 'RIDE' | 'TRANSFER'; trunk: string | null }
export interface NetworkResponse { stations: NetworkStation[]; edges: NetworkEdge[] }
export interface MetaResponse {
  version: string | null; fetchedOn: string | null; sourceName: string | null;
  sourceUrl: string | null; license: string | null; attribution: string;
  rideSpeedKmh: number; dwellSeconds: number; defaultTransferPenaltySeconds: number;
  stationCount: number; connectionCount: number;
}
export interface RouteRequest {
  originId: number; destinationId: number; algorithm: 'BFS' | 'DIJKSTRA' | 'ASTAR';
  closedStationIds?: number[]; transferPenaltySeconds?: number;
}
export interface RouteStep {
  stationId: number; name: string; lat: number; lon: number;
  legToNext: 'RIDE' | 'TRANSFER' | null; trunkLetter: string | null;
  noStop: boolean;
}
export interface RouteResponse {
  algorithm: string; status: string; totalSeconds: number; stops: number; transfers: number;
  path: RouteStep[]; exploredCount: number; explored: number[]; computeMicros: number;
}
export interface CompareResponse { results: RouteResponse[]; note: string | null }
export interface Account { authenticated: boolean; id: number | null; email: string | null; lang: string | null }
export interface StationSummary { id: number; name: string }
export interface Favorite {
  id: number; origin: StationSummary; destination: StationSummary;
  algorithm: string; createdAt: string;
}

export const api = {
  health: () => request<{ status: string }>('/api/health'),
  meta: () => request<MetaResponse>('/api/meta'),
  network: () => request<NetworkResponse>('/api/network'),
  stations: (query: string, signal?: AbortSignal) => request<StationSuggestion[]>(`/api/stations?q=${encodeURIComponent(query)}`, { signal }),
  route: (body: RouteRequest, signal?: AbortSignal) => request<RouteResponse>('/api/routes', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body), signal }),
  compare: (body: Omit<RouteRequest, 'algorithm'>, signal?: AbortSignal) => request<CompareResponse>('/api/routes/compare', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body), signal }),
  me: () => request<Account>('/api/auth/me'),
  register: (email: string, password: string, lang: string) => request<Account>('/api/auth/register', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ email, password, lang }) }),
  login: (email: string, password: string) => request<Account>('/api/auth/login', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ email, password }) }),
  logout: () => request<void>('/api/auth/logout', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: '{}' }),
  favorites: () => request<Favorite[]>('/api/favorites'),
  saveFavorite: (originId: number, destinationId: number, algorithm: string) => request<Favorite>('/api/favorites', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ originId, destinationId, algorithm }) }),
  deleteFavorite: (id: number) => request<void>(`/api/favorites/${id}`, { method: 'DELETE' }),
};
