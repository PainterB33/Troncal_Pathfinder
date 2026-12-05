import { useEffect, useRef, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { api, ApiError, type NetworkResponse, type RouteRequest, type RouteResponse, type StationSuggestion } from './api/client';
import MapView from './components/MapView';
import ResultPanel from './components/ResultPanel';
import StationSearch from './components/StationSearch';

export default function App() {
  const { t, i18n } = useTranslation();
  const [language, setLanguage] = useState(i18n.language.startsWith('en') ? 'en' : 'es');
  const [network, setNetwork] = useState<NetworkResponse | null>(null);
  const [networkLoading, setNetworkLoading] = useState(true);
  const [networkError, setNetworkError] = useState(false);
  const [origin, setOrigin] = useState<StationSuggestion | null>(null);
  const [destination, setDestination] = useState<StationSuggestion | null>(null);
  const [activeField, setActiveField] = useState<'origin' | 'destination'>('origin');
  const [algorithm, setAlgorithm] = useState<RouteRequest['algorithm']>('ASTAR');
  const [routeResult, setRouteResult] = useState<RouteResponse | null>(null);
  const [routeError, setRouteError] = useState<string | null>(null);
  const [routeLoading, setRouteLoading] = useState(false);
  const routeController = useRef<AbortController | null>(null);

  useEffect(() => {
    let active = true;
    api.network()
      .then((response) => { if (active) setNetwork(response); })
      .catch(() => { if (active) setNetworkError(true); })
      .finally(() => { if (active) setNetworkLoading(false); });
    return () => { active = false; };
  }, []);

  useEffect(() => () => routeController.current?.abort(), []);

  function clearRoute() {
    routeController.current?.abort();
    routeController.current = null;
    setRouteResult(null);
    setRouteError(null);
    setRouteLoading(false);
  }

  function selectOrigin(station: StationSuggestion | null) {
    setOrigin(station);
    clearRoute();
  }

  function selectDestination(station: StationSuggestion | null) {
    setDestination(station);
    clearRoute();
  }

  async function calculateRoute(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!origin || !destination) return;

    routeController.current?.abort();
    const controller = new AbortController();
    routeController.current = controller;
    setRouteLoading(true);
    setRouteResult(null);
    setRouteError(null);

    try {
      const result = await api.route({
        originId: origin.id,
        destinationId: destination.id,
        algorithm,
      }, controller.signal);
      if (!controller.signal.aborted) setRouteResult(result);
    } catch (error) {
      if (controller.signal.aborted) return;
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

  function changeLanguage(next: 'es' | 'en') {
    setLanguage(next);
    void i18n.changeLanguage(next);
  }

  return (
    <div className="app-shell">
      <header className="topbar">
        <a className="wordmark" href="#inicio" aria-label={t('brand')}>
          <span className="wordmark-mark" aria-hidden="true"><i>A</i><i>B</i><i>G</i></span>
          <span>{t('brand')}</span>
        </a>
        <div className="language-switch" aria-label={t('language')}>
          <button type="button" aria-pressed={language === 'es'} onClick={() => changeLanguage('es')}>ES</button>
          <span aria-hidden="true">/</span>
          <button type="button" aria-pressed={language === 'en'} onClick={() => changeLanguage('en')}>EN</button>
        </div>
      </header>

      <main id="inicio">
        <section className="intro" aria-labelledby="intro-title">
          <div className="intro-copy">
            <p className="route-kicker"><span className="route-dot" />{t('tagline')}</p>
            <h1 id="intro-title">{t('introTitle')}</h1>
            <p className="intro-description">{t('introBody')}</p>
          </div>
          <form className="route-form" aria-label={t('routeSearch')} onSubmit={calculateRoute} aria-busy={routeLoading}>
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
              {t('mapChooseHint', { field: t(activeField) })}
            </p>
            <label className="route-algorithm">
              <span>{t('algorithm')}</span>
              <select
                value={algorithm}
                onChange={(event) => {
                  setAlgorithm(event.currentTarget.value as RouteRequest['algorithm']);
                  clearRoute();
                }}
              >
                <option value="BFS">{t('algorithmBfs')}</option>
                <option value="DIJKSTRA">{t('algorithmDijkstra')}</option>
                <option value="ASTAR">{t('algorithmAstar')}</option>
              </select>
            </label>
            <button className="compare-button" type="submit" disabled={!origin || !destination || routeLoading}>
              {routeLoading ? t('calculatingRoute') : t('calculateRoute')}
            </button>
            {routeError && <p className="route-request-error" role="alert">{t(routeError)}</p>}
          </form>
        </section>

        {routeResult && (
          <ResultPanel
            result={routeResult}
            language={language}
            algorithmLabel={t(`algorithm${routeResult.algorithm === 'BFS' ? 'Bfs' : routeResult.algorithm === 'DIJKSTRA' ? 'Dijkstra' : 'Astar'}`)}
            trunks={[...new Map((network?.stations ?? []).map((station) => [station.trunk.letter, station.trunk])).values()]}
            labels={{
              heading: t('resultHeading'),
              estimatedTime: t('estimatedTime'),
              stops: t('stops'),
              transfers: t('resultTransfers'),
              explored: t('explored'),
              computeTime: t('computeTime'),
              estimateNote: t('estimateNote'),
              alreadyThere: t('alreadyThere'),
              noRoute: t('noRoute'),
              endpointClosed: t('endpointClosed'),
              steps: t('steps'),
              routeDiagram: t('routeDiagram'),
              transfer: t('transfer'),
              unknownTrunk: t('unknownTrunk'),
              stationCount: (count) => t(count === 1 ? 'oneIntermediate' : 'manyIntermediates', { count }),
              expand: t('expandStops'),
              collapse: t('collapseStops'),
              sameStation: t('sameStation'),
            }}
          />
        )}

        <section className="map-panel" aria-labelledby="map-title">
          <div className="map-heading"><h2 id="map-title">{t('mapTitle')}</h2><span className="map-coordinate">BOGOTÁ · CO</span></div>
          <div className="map-canvas">
            <MapView
              network={network}
              route={routeResult}
              loading={networkLoading}
              error={networkError}
              onStationSelect={(station) => {
                const choice = { id: station.id, name: station.name };
                if (activeField === 'origin') selectOrigin(choice);
                else selectDestination(choice);
              }}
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
              }}
            />
          </div>
        </section>
      </main>

      <footer className="site-footer">
        <p>{t('attribution')}</p>
        <a href="https://datosabiertos-transmilenio.hub.arcgis.com/datasets/5365d814bbdd4062a59234eea7d70db7/about" target="_blank" rel="noreferrer">{t('openData')}</a>
      </footer>
    </div>
  );
}
