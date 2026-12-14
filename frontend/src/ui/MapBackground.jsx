import { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { TileLayer, useMap } from 'react-leaflet';
import { useTheme } from '../context/ThemeContext.jsx';
import { mapStyle } from '../utils/mapStyle.js';
import Icon from './Icon.jsx';

function MapAttribution({ fallback }) {
  const map = useMap();
  const [mode, setMode] = useState('intro');
  const expanded = mode !== 'closed';

  useEffect(() => {
    if (fallback || !expanded) return;
    const collapse = () => setMode('closed');
    const timer = mode === 'intro' && setTimeout(collapse, 5000);
    map.on('dragstart zoomstart click', collapse);
    return () => {
      clearTimeout(timer);
      map.off('dragstart zoomstart click', collapse);
    };
  }, [map, mode, expanded, fallback]);

  // The standard OpenStreetMap tile service requires a permanently visible credit.
  return createPortal(
    <div className="map-attribution">
      {!fallback && <button type="button" className="glass-icon" aria-label="Источники карты"
        aria-expanded={expanded} onClick={() => setMode(expanded ? 'closed' : 'open')}>
        <Icon name="info" size={20} />
      </button>}
      {(fallback || expanded) && <div className="map-credits" onFocus={() => setMode('open')}>
        {!fallback && <>
          <a href="https://openfreemap.org/" target="_blank" rel="noopener">OpenFreeMap</a>
          <a href="https://openmaptiles.org/" target="_blank" rel="noopener">© OpenMapTiles</a>
        </>}
        <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">© OpenStreetMap</a>
      </div>}
    </div>,
    map.getContainer().parentElement
  );
}

// Leaflet handles all gestures, controls and popups. MapLibre renders only the background.
const MapBackground = () => {
  const map = useMap();
  const { theme } = useTheme();
  const container = useRef(null);
  const vector = useRef(null);
  const currentTheme = useRef(theme);
  const [fallback, setFallback] = useState(false);

  useEffect(() => {
    currentTheme.current = theme;
    vector.current?.setStyle(mapStyle(theme));
  }, [theme]);

  useEffect(() => {
    if (fallback) return;
    let disposed = false;
    let timeout;
    const fail = () => { if (!disposed) setFallback(true); };
    const camera = () => {
      const { lat, lng } = map.getCenter();
      // Leaflet tiles are 256px, MapLibre tiles are 512px.
      return { center: [lng, lat], zoom: map.getZoom() - 1 };
    };
    const sync = () => vector.current?.jumpTo(camera());
    const resize = () => { vector.current?.resize(); sync(); };
    const start = async () => {
      const [{ default: maplibre }] = await Promise.all([
        import('maplibre-gl'),
        import('maplibre-gl/dist/maplibre-gl.css'),
      ]);
      if (disposed) return;
      const background = new maplibre.Map({
        container: container.current, style: mapStyle(currentTheme.current), ...camera(),
        interactive: false, attributionControl: false, trackResize: false,
        pixelRatio: Math.min(2, window.devicePixelRatio || 1),
      });
      vector.current = background;
      map.on('move', sync);
      map.on('resize', resize);
      background.once('webglcontextlost', fail);
      background.on('error', event => {
        if (event.sourceId === 'city' && !event.tile) fail();
      });
      background.once('load', () => clearTimeout(timeout));
    };
    timeout = setTimeout(fail, 15000);
    start().catch(fail);
    return () => {
      disposed = true;
      clearTimeout(timeout);
      map.off('move', sync);
      map.off('resize', resize);
      if (vector.current) {
        vector.current.remove();
        vector.current = null;
      }
    };
  }, [map, fallback]);

  return (
    <>
      <MapAttribution fallback={fallback} />
      {fallback ? <TileLayer url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png" className="map-raster" /> : createPortal(
        <div className="map-vector" data-style={theme === 'dark' ? 'midnight' : 'mint'} aria-hidden="true" ref={container} />,
        map.getContainer()
      )}
    </>
  );
};

export default MapBackground;
