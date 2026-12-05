import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { api, type NetworkResponse, type StationSuggestion } from './api/client';
import MapView from './components/MapView';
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

  useEffect(() => {
    let active = true;
    api.network()
      .then((response) => { if (active) setNetwork(response); })
      .catch(() => { if (active) setNetworkError(true); })
      .finally(() => { if (active) setNetworkLoading(false); });
    return () => { active = false; };
  }, []);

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
          <div className="route-form" aria-label={t('routeSearch')}>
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
                onSelect={setOrigin}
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
                onSelect={setDestination}
                onFocus={() => setActiveField('destination')}
              />
            </div>
            <p className="map-select-hint" aria-live="polite">
              {t('mapChooseHint', { field: t(activeField) })}
            </p>
            <button className="compare-button" type="button" disabled>{t('compare')}</button>
          </div>
        </section>

        <section className="map-panel" aria-labelledby="map-title">
          <div className="map-heading"><h2 id="map-title">{t('mapTitle')}</h2><span className="map-coordinate">BOGOTÁ · CO</span></div>
          <div className="map-canvas">
            <MapView
              network={network}
              loading={networkLoading}
              error={networkError}
              onStationSelect={(station) => {
                const choice = { id: station.id, name: station.name };
                if (activeField === 'origin') setOrigin(choice);
                else setDestination(choice);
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
