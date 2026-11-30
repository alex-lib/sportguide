import { useEffect, useRef } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { MapContainer, TileLayer, Marker, Popup } from 'react-leaflet';
import L from 'leaflet';
import Modal from './Modal.jsx';
import Button from './Button.jsx';

const extractCoords = (url) => {
  if (!url) return null;
  const match = url.match(/q=([-\d.]+),([-\d.]+)/);
  if (!match) return null;
  const lat = parseFloat(match[1]);
  const lng = parseFloat(match[2]);
  if (isNaN(lat) || isNaN(lng)) return null;
  return [lat, lng];
};

const defaultIcon = new L.Icon({
  iconUrl:
    'https://unpkg.com/leaflet@1.9.4/dist/images/marker-icon.png',
  iconRetinaUrl:
    'https://unpkg.com/leaflet@1.9.4/dist/images/marker-icon-2x.png',
  shadowUrl: 'https://unpkg.com/leaflet@1.9.4/dist/images/marker-shadow.png',
  iconSize: [25, 41],
  iconAnchor: [12, 41],
  popupAnchor: [1, -34],
  shadowSize: [41, 41],
});

const MapView = ({ places, open, onClose, loading = false, error, onRetry }) => {
  const navigate = useNavigate();
  const location = useLocation();
  const close = useRef(onClose);
  const openEntry = useRef(null);
  const hasEntry = useRef(false);
  close.current = onClose;
  openEntry.current = () => navigate({ pathname: location.pathname, search: location.search }, { state: location.state });

  useEffect(() => {
    if (!open) { hasEntry.current = false; return; }
    // Give the map its own history entry: browser and Telegram Back close it
    // without leaving the catalog or losing filters/pagination.
    if (!hasEntry.current) {
      hasEntry.current = true;
      openEntry.current();
    }
    const back = () => close.current();
    const escape = event => { if (event.key === 'Escape') { event.preventDefault(); window.history.back(); } };
    window.addEventListener('popstate', back);
    window.addEventListener('keydown', escape);
    return () => {
      window.removeEventListener('popstate', back);
      window.removeEventListener('keydown', escape);
    };
  }, [open]);

  const validPlaces = places
    .map((p) => ({ ...p, latLng: extractCoords(p.coordinates) }))
    .filter((p) => p.latLng != null);

  if (loading || error || validPlaces.length === 0) {
    return (
      <Modal open={open} title="Карта" hideCancel onCancel={onClose} bodyClassName="map-modal-body">
        {loading ? <p role="status">Загружаем карту…</p> : error ? (
          <div><p role="alert">{error}</p><Button onClick={onRetry}>Повторить</Button></div>
        ) : <p role="status">По выбранным фильтрам нет мест с координатами.</p>}
      </Modal>
    );
  }

  const center = [
    validPlaces.reduce((s, p) => s + p.latLng[0], 0) / validPlaces.length,
    validPlaces.reduce((s, p) => s + p.latLng[1], 0) / validPlaces.length,
  ];

  return (
    <Modal open={open} title="Карта" hideCancel onCancel={onClose} bodyClassName="map-modal-body">
      <div className="map-container">
        <style>{`.map-container .leaflet-control-attribution { display: none !important; }`}</style>
        <MapContainer
          center={center}
          zoom={13}
          style={{ height: '100%', width: '100%' }}
        >
          <TileLayer
            url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
          />
          {validPlaces.map((place, i) => (
            <Marker key={place.id || i} position={place.latLng} icon={defaultIcon}>
              <Popup>
                <strong>{place.name}</strong>
                {place.address && <br />}
                {place.address}
                <br />
                <a
                  href={place.coordinates}
                  target="_blank"
                  rel="noopener noreferrer"
                >
                  Открыть в Google Maps
                </a>
              </Popup>
            </Marker>
          ))}
        </MapContainer>
      </div>
    </Modal>
  );
};

export default MapView;
