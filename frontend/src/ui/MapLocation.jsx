import { useState } from 'react';
import { Circle, CircleMarker, Pane, useMap } from 'react-leaflet';
import { createPortal } from 'react-dom';
import { LocateFixed } from 'lucide-react';
import { useUserLocation } from '../context/useUserLocation.js';

// Keep React controls outside Leaflet's drag and double-click handlers.
const MapLocation = () => {
  const map = useMap();
  const { location, pending, locate } = useUserLocation();
  const [error, setError] = useState('');
  const showLocation = async () => {
    setError('');
    try {
      const fix = await locate();
      if (map.getContainer().isConnected) map.setView(fix.position, Math.max(map.getZoom(), 15), { animate: false });
    } catch (reason) {
      setError(reason.message);
    }
  };

  return (
    <>
      {location && (
        <>
          {location.accuracy && <Circle center={location.position} radius={location.accuracy} interactive={false}
            pathOptions={{ color: '#3086fc', weight: 1, opacity: 0.4, fillOpacity: 0.12 }} />}
          <Pane name="my-position" style={{ zIndex: 625, pointerEvents: 'none' }}>
            <CircleMarker className="user-position" center={location.position} radius={9} interactive={false}
              pathOptions={{ color: '#fff', weight: 3, fillColor: '#227af1', fillOpacity: 1 }} />
          </Pane>
        </>
      )}
      {createPortal(<>
        <button type="button" className="glass-icon map-locate" aria-label="Моё местоположение"
          onClick={showLocation} disabled={pending} aria-busy={pending}>
          <LocateFixed size={23} />
        </button>
        {(pending || error) && <div className="map-location-message" role="status">
          {pending ? 'Определяем местоположение…' : error}
          {!pending && <button type="button" aria-label="Скрыть сообщение" onClick={() => setError('')}>×</button>}
        </div>}
      </>, map.getContainer().parentElement)}
    </>
  );
};

export default MapLocation;
