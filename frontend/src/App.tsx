import { useEffect, useMemo, useRef, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { api, ApiError, type CompareResponse, type MetaResponse, type NetworkResponse, type RouteRequest, type RouteResponse, type StationSuggestion } from './api/client';
import AccountPanel from './components/AccountPanel';
import CompareTable from './components/CompareTable';
import MapView from './components/MapView';
import ResultPanel from './components/ResultPanel';
import StationSearch from './components/StationSearch';
import { planMapPick } from './mapSelection';

export default function App() {
  const { t, i18n } = useTranslation();
  const [language, setLanguage] = useState<'es' | 'en'>(i18n.language.startsWith('en') ? 'en' : 'es');
  const [network, setNetwork] = useState<NetworkResponse | null>(null);
  const [meta, setMeta] = useState<MetaResponse | null>(null);
  const [networkLoading, setNetworkLoading] = useState(true);
  const [networkError, setNetworkError] = useState(false);
  const [serverSleeping, setServerSleeping] = useState(false);
  const [origin, setOrigin] = useState<StationSuggestion | null>(null);
  const [destination, setDestination] = useState<StationSuggestion | null>(null);
  const [activeField, setActiveField] = useState<'origin' | 'destination'>('origin');
  const [algorithm, setAlgorithm] = useState<RouteRequest['algorithm']>('ASTAR');
  const [routeResult, setRouteResult] = useState<RouteResponse | null>(null);
  const [comparison, setComparison] = useState<CompareResponse | null>(null);
  const [isPlayingExploration, setIsPlayingExploration] = useState(false);
  const [showExploredStations, setShowExploredStations] = useState(true);
  const [explorationCount, setExplorationCount] = useState(0);
  const [routeError, setRouteError] = useState<string | null>(null);
  const [routeLoading, setRouteLoading] = useState(false);
  const [manualClosedStationIds, setManualClosedStationIds] = useState<Set<number>>(() => new Set());
  const [respectDatasetClosures, setRespectDatasetClosures] = useState(true);
  const [hasCalculatedRoute, setHasCalculatedRoute] = useState(false);
  const routeController = useRef<AbortController | null>(null);
  const datasetClosedStationIds = useMemo(
    () => (network?.stations ?? []).filter((station) => station.closedByDataset).map((station) => station.id),
    [network],
  );
  const closedStationIds = useMemo(() => [...new Set([
    ...manualClosedStationIds,
    ...(respectDatasetClosures ? datasetClosedStationIds : []),
  ])].sort((a, b) => a - b), [datasetClosedStationIds, manualClosedStationIds, respectDatasetClosures]);

  useEffect(() => {
    let active = true;
    const slowNotice = window.setTimeout(() => { if (active) setServerSleeping(true); }, 4000);
    api.network()
      .then((response) => { if (active) { setNetwork(response); setServerSleeping(false); } })
      .catch(() => { if (active) { setNetworkError(true); setServerSleeping(true); } })
      .finally(() => { if (active) { window.clearTimeout(slowNotice); setNetworkLoading(false); } });
    api.meta()
      .then((response) => { if (active) setMeta(response); })
      .catch(() => { /* the footer simply omits the dataset date */ });
    return () => { active = false; window.clearTimeout(slowNotice); };
  }, []);

  function retryNetwork() {
    setNetworkLoading(true);
    const slowNotice = window.setTimeout(() => setServerSleeping(true), 4000);
    api.network()
      .then((response) => {
        setNetwork(response);
        setNetworkError(false);
        setServerSleeping(false);
      })
      .catch(() => {
        setNetworkError(true);
        setServerSleeping(true);
      })
      .finally(() => {
        window.clearTimeout(slowNotice);
        setNetworkLoading(false);
      });
  }

  useEffect(() => () => routeController.current?.abort(), []);

  useEffect(() => {
    if (!isPlayingExploration || !routeResult) return;
    const exploredCount = routeResult.explored.length;
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      setExplorationCount(exploredCount);
      setIsPlayingExploration(false);
      return;
    }
    let count = 0;
    const timer = window.setInterval(() => {
      count += 1;
      setExplorationCount(count);
      if (count >= exploredCount) setIsPlayingExploration(false);
    }, 260);
    return () => window.clearInterval(timer);
  }, [isPlayingExploration, routeResult]);

  function clearRoute() {
    routeController.current?.abort();
    routeController.current = null;
    setRouteResult(null);
    setComparison(null);
    setRouteError(null);
    setRouteLoading(false);
    setHasCalculatedRoute(false);
    setIsPlayingExploration(false);
    setShowExploredStations(true);
    setExplorationCount(0);
  }

  function selectOrigin(station: StationSuggestion | null) {
    setOrigin(station);
    clearRoute();
  }

  function selectDestination(station: StationSuggestion | null) {
    setDestination(station);
    clearRoute();
  }

  function handleMapStationSelect(station: { id: number; name: string }) {
    const pick = planMapPick({ activeField, origin, destination }, station);
    if (!pick) return;
    if (pick.field === 'origin') selectOrigin(pick.station);
    else selectDestination(pick.station);
    setActiveField(pick.nextActiveField);
  }

  async function runRouteCalculation(blockedStationIds: number[]) {
    if (!origin || !destination) return;

    routeController.current?.abort();
    const controller = new AbortController();
    routeController.current = controller;
    setRouteLoading(true);
    setRouteResult(null);
    setComparison(null);
    setIsPlayingExploration(false);
    setShowExploredStations(true);
    setRouteError(null);
    setHasCalculatedRoute(true);

    try {
      const result = await api.compare({
        originId: origin.id,
        destinationId: destination.id,
        closedStationIds: blockedStationIds,
      }, controller.signal);
      if (!controller.signal.aborted) {
        setComparison(result);
        setServerSleeping(false);
        const selectedResult = result.results.find((item) => item.algorithm === algorithm) ?? result.results[0] ?? null;
        setRouteResult(selectedResult);
        setShowExploredStations(true);
        setExplorationCount(selectedResult?.explored.length ?? 0);
      }
    } catch (error) {
      if (controller.signal.aborted) return;
      if (!(error instanceof ApiError) || error.status >= 500) setServerSleeping(true);
      if (error instanceof ApiError && error.code === 'STATION_NOT_FOUND') setRouteError('routeStationMissing');
      else if (error instanceof ApiError && error.code === 'INVALID_REQUEST') setRouteError('routeValidationError');
      else if (error instanceof ApiError) setRouteError(error.status >= 500 ? 'routeServerError' : 'routeValidationError');
      else setRouteError('routeConnectionError');
    } finally {
      if (routeController.current === controller) {
        routeController.current = null;
        setRouteLoading(false);
      }
    }
  }

  function calculateRoute(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    void runRouteCalculation(closedStationIds);
  }

  function selectComparedAlgorithm(result: RouteResponse) {
    setAlgorithm(result.algorithm as RouteRequest['algorithm']);
    setRouteResult(result);
    setExplorationCount(result.explored.length);
    setIsPlayingExploration(false);
    setShowExploredStations(true);
  }

  function replayExploration() {
    if (!routeResult || routeResult.explored.length === 0) return;
    setShowExploredStations(true);
    setExplorationCount(0);
    setIsPlayingExploration(true);
  }

  function toggleExploredStations() {
    setShowExploredStations((visible) => !visible);
    setIsPlayingExploration(false);
    setExplorationCount(routeResult?.explored.length ?? 0);
  }

  function toggleStationClosure(stationId: number) {
    const nextManualClosures = new Set(manualClosedStationIds);
    if (nextManualClosures.has(stationId)) nextManualClosures.delete(stationId);
    else nextManualClosures.add(stationId);
    setManualClosedStationIds(nextManualClosures);

    const nextBlockedIds = new Set(respectDatasetClosures ? datasetClosedStationIds : []);
    for (const id of nextManualClosures) nextBlockedIds.add(id);
    if (hasCalculatedRoute) void runRouteCalculation([...nextBlockedIds].sort((a, b) => a - b));
  }

  function toggleDatasetClosures() {
    const nextRespect = !respectDatasetClosures;
    setRespectDatasetClosures(nextRespect);
    const nextBlockedIds = new Set(manualClosedStationIds);
    if (nextRespect) for (const id of datasetClosedStationIds) nextBlockedIds.add(id);
    if (hasCalculatedRoute) void runRouteCalculation([...nextBlockedIds].sort((a, b) => a - b));
  }

  function changeLanguage(next: 'es' | 'en') {
    setLanguage(next);
    void i18n.changeLanguage(next);
  }

  function formatDatasetDate(value: string) {
    const [year, month, day] = value.split('-').map(Number);
    if (!year || !month || !day) return value;
    return new Date(year, month - 1, day).toLocaleDateString(language, { year: 'numeric', month: 'long', day: 'numeric' });
  }

  function algorithmName(value: string) {
    return t(`algorithm${value === 'BFS' ? 'Bfs' : value === 'DIJKSTRA' ? 'Dijkstra' : 'Astar'}`);
  }

  function loadFavorite(favorite: { origin: { id: number; name: string }; destination: { id: number; name: string }; algorithm: string }) {
    setOrigin(favorite.origin);
    setDestination(favorite.destination);
    setAlgorithm(favorite.algorithm as RouteRequest['algorithm']);
    setActiveField('origin');
    clearRoute();
    window.requestAnimationFrame(() => {
      document.getElementById('route-form')?.scrollIntoView({ block: 'center' });
      document.querySelector<HTMLButtonElement>('#route-form .compare-button')?.focus({ preventScroll: true });
    });
  }

  return (
    <div className="app-shell">
      <header className="topbar">
        <a className="wordmark" href="#inicio" aria-label={t('brand')}>
          <span>{t('brand')}</span>
        </a>
        <nav className="header-actions" aria-label={t('accountLink')}>
          <a className="account-link" href="#cuenta">{t('accountLink')}</a>
        </nav>
        <div className="language-switch" aria-label={t('language')}>
          <button type="button" aria-pressed={language === 'es'} onClick={() => changeLanguage('es')}>ES</button>
          <span aria-hidden="true">/</span>
          <button type="button" aria-pressed={language === 'en'} onClick={() => changeLanguage('en')}>EN</button>
        </div>
      </header>

      {serverSleeping && (
        <aside className="server-sleeping" role="status" aria-live="polite">
          <span>{t('serverSleeping')}</span>
          <button type="button" onClick={retryNetwork} disabled={networkLoading}>{t(networkLoading ? 'checkingServer' : 'retryServer')}</button>
        </aside>
      )}

      <main id="inicio" className="workspace">
        <aside className="control-column" aria-label={t('routeSearch')}>
          <section className="intro" aria-labelledby="intro-title">
            <h1 id="intro-title">{t('introTitle')}</h1>
            <form id="route-form" className="route-form" aria-label={t('routeSearch')} onSubmit={calculateRoute} aria-busy={routeLoading}>
            <div className="route-fields">
              <StationSearch
                field="origin"
                active={activeField === 'origin'}
                label={t('origin')}
                selected={origin}
                placeholder={t('chooseStation')}
                clearLabel={t('clearStation')}
                searchingLabel={t('searchingStations')}
                noResultsLabel={t('noStationMatches')}
                errorLabel={t('stationSearchError')}
                onSelect={selectOrigin}
                onFocus={() => setActiveField('origin')}
              />
              <span className="field-connector" aria-hidden="true" />
              <StationSearch
                field="destination"
                active={activeField === 'destination'}
                label={t('destination')}
                selected={destination}
                placeholder={t('chooseStation')}
                clearLabel={t('clearStation')}
                searchingLabel={t('searchingStations')}
                noResultsLabel={t('noStationMatches')}
                errorLabel={t('stationSearchError')}
                onSelect={selectDestination}
                onFocus={() => setActiveField('destination')}
              />
            </div>
            <p className="map-select-hint" aria-live="polite">
              {origin && destination ? t('mapClosureHint') : t('mapChooseHint', { field: t(activeField) })}
            </p>
            <button className="compare-button" type="submit" disabled={!origin || !destination || routeLoading}>
              {routeLoading ? t('calculatingRoute') : t('compare')}
            </button>
            {routeError && <p className="route-request-error" role="alert">{t(routeError)}</p>}
            </form>
          </section>

          {comparison && (
          <>
            <CompareTable
              results={comparison.results}
              selectedAlgorithm={algorithm}
              language={language}
              onSelect={selectComparedAlgorithm}
              labels={{
                heading: t('comparisonHeading'), algorithm: t('comparisonAlgorithm'), time: t('estimatedTime'),
                stops: t('stops'), transfers: t('resultTransfers'), explored: t('explored'), compute: t('computeTime'),
                selected: t('algorithmSelected'), choose: t('algorithmChoose'), algorithmName,
              }}
            />
            {comparison.note === 'BFS_DIFFERS' && <p className="compare-note" role="note">{t('bfsDifference')}</p>}
          </>
        )}

          {routeResult && (
          <ResultPanel
            result={routeResult}
            language={language}
            algorithmLabel={algorithmName(routeResult.algorithm)}
            trunks={[...new Map((network?.stations ?? []).map((station) => [station.trunk.letter, station.trunk])).values()]}
            labels={{
              heading: t('resultHeading'),
              estimateNote: t('estimateNote'),
              alreadyThere: t('alreadyThere'),
              noRoute: closedStationIds.length > 0 ? t('noRouteWithClosures') : t('noRoute'),
              endpointClosed: t('endpointClosed'),
              steps: t('steps'),
              routeDiagram: t('routeDiagram'),
              transfer: t('transfer'),
              unknownTrunk: t('unknownTrunk'),
              stationCount: (count) => t(count === 1 ? 'oneIntermediate' : 'manyIntermediates', { count }),
              expand: t('expandStops'),
              collapse: t('collapseStops'),
              sameStation: t('sameStation'),
              noStop: t('noStop'),
            }}
          />
          )}

          <AccountPanel
            language={language}
            origin={origin}
            destination={destination}
            algorithm={algorithm}
            canSaveRoute={Boolean(origin && destination && routeResult && (routeResult.status === 'OK' || routeResult.status === 'ALREADY_THERE'))}
            onLoadFavorite={loadFavorite}
          />
        </aside>

        <section className="map-panel" aria-labelledby="map-title">
          <div className="map-heading">
            <h2 id="map-title">{t('mapTitle')}</h2>
            <div className="map-heading__controls">
              {comparison && (
                <>
                  <button className="exploration-button" type="button" onClick={replayExploration} disabled={isPlayingExploration || !routeResult?.explored.length}>
                    {isPlayingExploration ? t('replayingExploration') : t('replayExploration')}
                  </button>
                  <button className="exploration-toggle" type="button" onClick={toggleExploredStations} aria-pressed={showExploredStations} disabled={!routeResult?.explored.length}>
                    {t(showExploredStations ? 'hideExplored' : 'showExplored')}
                  </button>
                </>
              )}
              <label className="dataset-closure-toggle">
                <input
                  type="checkbox"
                  checked={respectDatasetClosures}
                  onChange={toggleDatasetClosures}
                  disabled={networkLoading || networkError}
                />
              <span>{t('respectDatasetClosures')} <b className="dataset-closure-count">{datasetClosedStationIds.length}</b></span>
              </label>
            </div>
          </div>
          <div className="map-canvas">
            <MapView
              network={network}
              route={routeResult}
              originStationId={origin?.id ?? null}
              destinationStationId={destination?.id ?? null}
              exploredStationIds={routeResult && showExploredStations ? (isPlayingExploration ? routeResult.explored.slice(0, explorationCount) : routeResult.explored) : []}
              closedStationIds={closedStationIds}
              manualClosedStationIds={[...manualClosedStationIds]}
              onToggleStationClosure={toggleStationClosure}
              respectDatasetClosures={respectDatasetClosures}
              loading={networkLoading}
              error={networkError}
              onStationSelect={handleMapStationSelect}
              labels={{
                mapLabel: t('mapLabel'),
                loading: t('mapLoading'),
                error: t('mapError'),
                empty: t('mapEmpty'),
                transfers: t('transfers'),
                closedLabel: t('closedLabel'),
                worksLegend: t('worksLegend'),
                worksOpen: t('worksOpen'),
                worksClosed: t('worksClosed'),
                temporaryClosure: t('temporaryClosure'),
                stationStatus: t('trunkLegend'),
                closeStation: t('closeStation'),
                reopenStation: t('reopenStation'),
                restoreDatasetState: t('restoreDatasetState'),
                manualClosure: t('manualClosure'),
                datasetClosureIgnored: t('datasetClosureIgnored'),
                exploredLegend: t('exploredLegend'),
                originLegend: t('originLegend'),
                destinationLegend: t('destinationLegend'),
                selectedRouteLegend: t('selectedRouteLegend'),
              }}
            />
          </div>
        </section>
      </main>

      <footer className="site-footer">
        {meta?.fetchedOn && <p>{t('datasetDate', { date: formatDatasetDate(meta.fetchedOn) })}</p>}
        <p>{t('attribution')} <a href="https://creativecommons.org/licenses/by-sa/4.0/" target="_blank" rel="noreferrer">CC BY-SA 4.0</a></p>
        <a href="https://datosabiertos-transmilenio.hub.arcgis.com/datasets/5365d814bbdd4062a59234eea7d70db7/about" target="_blank" rel="noreferrer">{t('openData')}</a>
      </footer>
    </div>
  );
}
