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
      algorithm: 'Algoritmo',
      algorithmBfs: 'Menos paradas (BFS)', algorithmDijkstra: 'Menor tiempo (Dijkstra)',
      algorithmAstar: 'Menor tiempo, explora menos (A*)',
      calculateRoute: 'Calcular ruta', calculatingRoute: 'Calculando…',
      resultHeading: 'Ruta calculada', estimatedTime: 'Tiempo estimado', stops: 'Paradas',
      resultTransfers: 'Transbordos', explored: 'Estaciones exploradas', computeTime: 'Cómputo',
      estimateNote: 'El tiempo es una estimación, no un horario.', alreadyThere: 'Ya estás en esa estación.',
      noRoute: 'No hay una ruta disponible entre estas estaciones. Prueba con otro origen o destino.',
      endpointClosed: 'El origen o el destino está cerrado. Elige otra estación o vuelve a abrirlo.',
      routeStationMissing: 'Una estación ya no está disponible. Elígela de nuevo.',
      routeValidationError: 'Revisa el origen y el destino e inténtalo otra vez.',
      routeConnectionError: 'No pudimos conectar con la API. Comprueba que esté en marcha y vuelve a intentar.',
      routeServerError: 'El servidor no pudo calcular la ruta. Vuelve a intentarlo.',
      steps: 'Recorrido', routeDiagram: 'Recorrido por troncales', transfer: 'Transbordo',
      unknownTrunk: 'Troncal', oneIntermediate: '{{count}} estación intermedia',
      manyIntermediates: '{{count}} estaciones intermedias', expandStops: 'Mostrar estaciones intermedias',
      collapseStops: 'Ocultar estaciones intermedias', sameStation: 'Ya estás aquí.',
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
      algorithm: 'Algorithm',
      algorithmBfs: 'Fewest stops (BFS)', algorithmDijkstra: 'Shortest time (Dijkstra)',
      algorithmAstar: 'Shortest time, fewer stations explored (A*)',
      calculateRoute: 'Calculate route', calculatingRoute: 'Calculating…',
      resultHeading: 'Route calculated', estimatedTime: 'Estimated time', stops: 'Stops',
      resultTransfers: 'Transfers', explored: 'Stations explored', computeTime: 'Compute',
      estimateNote: 'Travel time is an estimate, not a timetable.', alreadyThere: 'You are already at this station.',
      noRoute: 'There is no route between these stations. Try a different origin or destination.',
      endpointClosed: 'The origin or destination is closed. Choose another station or reopen it.',
      routeStationMissing: 'A station is no longer available. Select it again.',
      routeValidationError: 'Check the origin and destination, then try again.',
      routeConnectionError: 'We could not reach the API. Check that it is running, then try again.',
      routeServerError: 'The server could not calculate this route. Please try again.',
      steps: 'Route steps', routeDiagram: 'Route by trunk', transfer: 'Transfer',
      unknownTrunk: 'Trunk', oneIntermediate: '{{count}} intermediate station',
      manyIntermediates: '{{count}} intermediate stations', expandStops: 'Show intermediate stations',
      collapseStops: 'Hide intermediate stations', sameStation: 'You are already here.',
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
