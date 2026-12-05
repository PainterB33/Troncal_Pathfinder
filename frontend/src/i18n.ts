import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';

const savedLanguage = localStorage.getItem('pathfinder-language');

void i18n.use(initReactI18next).init({
  resources: {
    es: { translation: {
      brand: 'Troncal Pathfinder', tagline: 'Rutas que se pueden explicar.',
      introTitle: 'Bogotá se mueve por líneas.', introBody: 'Elige dos estaciones. Compara cómo tres algoritmos recorren la red troncal para conectarlas.',
      origin: 'Origen', destination: 'Destino', chooseStation: 'Elige una estación',
      compare: 'Comparar rutas', mapTitle: 'Red troncal', mapPlaceholder: 'El mapa de estaciones toma forma en la siguiente tarea.',
      attribution: 'Datos: TRANSMILENIO S.A., Portal de Datos Abiertos · CC BY-SA 4.0. Red derivada y tiempos estimados.',
      openData: 'Ver fuente de datos', language: 'Idioma',
    } },
    en: { translation: {
      brand: 'Troncal Pathfinder', tagline: 'Routes you can explain.',
      introTitle: 'Bogotá moves on lines.', introBody: 'Choose two stations. Compare how three algorithms travel the trunk network between them.',
      origin: 'From', destination: 'To', chooseStation: 'Choose a station',
      compare: 'Compare routes', mapTitle: 'Trunk network', mapPlaceholder: 'The station map takes shape in the next task.',
      attribution: 'Data: TRANSMILENIO S.A., Open Data Portal · CC BY-SA 4.0. Derived network and estimated times.',
      openData: 'View data source', language: 'Language',
    } },
  },
  lng: savedLanguage === 'en' ? 'en' : 'es', fallbackLng: 'es', interpolation: { escapeValue: false },
});

i18n.on('languageChanged', (language) => {
  localStorage.setItem('pathfinder-language', language);
  document.documentElement.lang = language;
});

export default i18n;
