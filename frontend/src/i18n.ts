import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';

const savedLanguage = localStorage.getItem('pathfinder-language');

void i18n.use(initReactI18next).init({
  resources: {
    es: { translation: {
      brand: 'Troncal Pathfinder', tagline: 'Rutas que se pueden explicar.',
      introTitle: 'Bogotá se mueve por líneas.', introBody: 'Elige dos estaciones. Compara cómo tres algoritmos recorren la red troncal para conectarlas.',
      origin: 'Origen', destination: 'Destino', chooseStation: 'Elige una estación',
      routeSearch: 'Búsqueda de ruta',
      clearStation: 'Quitar estación', searchingStations: 'Buscando estaciones…', noStationMatches: 'No hay coincidencias.',
      stationSearchError: 'No se pudieron buscar estaciones.', mapChooseHint: 'Haz clic en el mapa para elegir una estación como {{field}}.',
      compare: 'Comparar rutas', mapTitle: 'Red troncal', mapLabel: 'Mapa de estaciones de la red troncal',
      mapLoading: 'Cargando estaciones…', mapError: 'No se pudieron cargar las estaciones. Inicia la API y recarga esta página.',
      mapEmpty: 'La red no tiene estaciones disponibles.', trunkLegend: 'Colores y letras de las troncales', transfers: 'Transbordo',
      closedLabel: 'Cierre según el dataset', worksLegend: 'En servicio con obras',
      worksOpen: 'En servicio · con obras', worksClosed: 'Cierre por obras (según el dataset)',
      temporaryClosure: 'Cierre temporal (según el dataset)',
      attribution: 'Datos: TRANSMILENIO S.A., Portal de Datos Abiertos · CC BY-SA 4.0. Red derivada y tiempos estimados.',
      openData: 'Ver fuente de datos', language: 'Idioma',
    } },
    en: { translation: {
      brand: 'Troncal Pathfinder', tagline: 'Routes you can explain.',
      introTitle: 'Bogotá moves on lines.', introBody: 'Choose two stations. Compare how three algorithms travel the trunk network between them.',
      origin: 'From', destination: 'To', chooseStation: 'Choose a station',
      routeSearch: 'Route search',
      clearStation: 'Clear station', searchingStations: 'Searching stations…', noStationMatches: 'No matches found.',
      stationSearchError: 'Stations could not be searched.', mapChooseHint: 'Click a station on the map to set it as {{field}}.',
      compare: 'Compare routes', mapTitle: 'Trunk network', mapLabel: 'Trunk network station map',
      mapLoading: 'Loading stations…', mapError: 'Stations could not be loaded. Start the API and reload this page.',
      mapEmpty: 'No stations are available in this network.', trunkLegend: 'Trunk letters and colors', transfers: 'Transfer',
      closedLabel: 'Closure in dataset', worksLegend: 'Operating with works',
      worksOpen: 'Operating · under works', worksClosed: 'Closed for works (according to the dataset)',
      temporaryClosure: 'Temporarily closed (according to the dataset)',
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
