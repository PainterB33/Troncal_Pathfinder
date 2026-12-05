import React from 'react';
import { createRoot } from 'react-dom/client';
import './i18n';
import 'leaflet/dist/leaflet.css';
import App from './App';
import './styles/tokens.css';
import './styles/global.css';

createRoot(document.getElementById('root')!).render(
  <React.StrictMode><App /></React.StrictMode>,
);
