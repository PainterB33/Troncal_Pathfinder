import { useState } from 'react';
import { useTranslation } from 'react-i18next';

export default function App() {
  const { t, i18n } = useTranslation();
  const [language, setLanguage] = useState(i18n.language.startsWith('en') ? 'en' : 'es');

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
          <div className="route-form" aria-label={t('compare')}>
            <label><span className="field-marker origin-marker" aria-hidden="true" />
              <span className="field-copy"><span className="field-label">{t('origin')}</span><span className="field-value">{t('chooseStation')}</span></span>
            </label>
            <span className="field-connector" aria-hidden="true" />
            <label><span className="field-marker destination-marker" aria-hidden="true" />
              <span className="field-copy"><span className="field-label">{t('destination')}</span><span className="field-value">{t('chooseStation')}</span></span>
            </label>
            <button className="compare-button" type="button" disabled>{t('compare')}</button>
          </div>
        </section>

        <section className="map-panel" aria-labelledby="map-title">
          <div className="map-heading"><h2 id="map-title">{t('mapTitle')}</h2><span className="map-coordinate">BOGOTÁ · CO</span></div>
          <div className="map-canvas" role="img" aria-label={t('mapPlaceholder')}>
            <span className="map-placeholder">{t('mapPlaceholder')}</span>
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
