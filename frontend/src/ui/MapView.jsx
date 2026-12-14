import { useEffect, useMemo } from 'react';
import { MapContainer, TileLayer, Marker, Popup, ZoomControl, AttributionControl } from 'react-leaflet';
import L from 'leaflet';
import markerIcon from 'leaflet/dist/images/marker-icon.png';
import markerIconRetina from 'leaflet/dist/images/marker-icon-2x.png';
import markerShadow from 'leaflet/dist/images/marker-shadow.png';
import Icon from './Icon.jsx';
import Modal from './Modal.jsx';
import Sheet from './Sheet.jsx';
import Button from './Button.jsx';
import MapLinks from './MapLinks.jsx';
import PlaceCard from '../components/PlaceCard.jsx';
import { placeMap } from '../utils/placeMap.js';
import { usePlaceMap } from './usePlaceMap.js';

const defaultIcon = new L.Icon({
  iconUrl: markerIcon,
  iconRetinaUrl: markerIconRetina,
  shadowUrl: markerShadow,
  iconSize: [25, 41],
  iconAnchor: [12, 41],
  popupAnchor: [1, -34],
  shadowSize: [41, 41],
});

const PlacePopup = ({ venues, chooseMap, openCard }) => {
  const first = venues[0];
  const multiple = venues.length > 1;
  const address = venues.every(place => place.address === first.address) && first.address;
  const title = place => address ? place.name.replace(` — ${address}`, '') : place.name;
  return (
    <Popup className="place-popup" minWidth={268} maxWidth={268} autoPanPadding={[12, 12]}>
      <div className="place-popup-venues">
        <strong>{multiple ? 'Выберите карточку' : title(first)}</strong>
        {address && <span>{address}</span>}
        {venues.map(place => (
          <Button size="sm" key={place.id} onClick={() => openCard(place.id)}>
            {multiple ? (
              <>
                <span>
                  {title(place)}
                  {venues.some(other => other.id !== place.id && other.name === place.name) && <small>{place.placeType}</small>}
                  {!address && place.address && <small>{place.address}</small>}
                </span>
                <Icon name="chevron-right" size={16} />
              </>
            ) : 'Открыть карточку'}
          </Button>
        ))}
      </div>
      <Button fullWidth size="sm" variant="ghost" aria-haspopup="dialog" onClick={() => chooseMap(first.coordinates)}>
        Открыть в другой карте
      </Button>
    </Popup>
  );
};

const MapView = ({ places, loading = false, error, onRetry }) => {
  const { map, openCard, mapCoordinates, chooseMap, back } = usePlaceMap();
  const selected = places.find(place => place.id === map.cardId);
  useEffect(() => {
    if (selected || mapCoordinates) return; // The active sheet handles Escape.
    const escape = event => {
      if (event.key === 'Escape') {
        event.preventDefault();
        back();
      }
    };
    window.addEventListener('keydown', escape);
    return () => window.removeEventListener('keydown', escape);
  }, [selected, mapCoordinates, back]);

  // A building can host several venues. Keep every card reachable from its pin.
  const markers = useMemo(() => {
    const groups = new Map();
    for (const place of places) {
      const point = placeMap(place.coordinates);
      if (!point) continue;
      const key = point.position.join(',');
      if (!groups.has(key)) groups.set(key, { key, point, venues: [] });
      groups.get(key).venues.push(place);
    }
    return [...groups.values()];
  }, [places]);

  if (loading || error || markers.length === 0) {
    return (
      <Modal open title="Карта" hideCancel bodyClassName="map-modal-body">
        {loading ? <p role="status">Загружаем карту…</p> : error ? (
          <div><p role="alert">{error}</p><Button onClick={onRetry}>Повторить</Button></div>
        ) : <p role="status">По выбранным фильтрам нет мест с координатами.</p>}
      </Modal>
    );
  }

  const center = [0, 1].map(axis =>
    markers.reduce((sum, marker) => sum + marker.point.position[axis], 0) / markers.length
  );

  return (
    <Modal open title="Карта" hideCancel bodyClassName="map-modal-body">
      <div className="map-container">
        <MapContainer center={center} zoom={13} zoomControl={false} attributionControl={false}
          style={{ height: '100%', width: '100%' }}>
          <TileLayer url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
            attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>' />
          <AttributionControl position="bottomleft" prefix={false} />
          <ZoomControl position="bottomright" zoomInTitle="Приблизить" zoomOutTitle="Отдалить" />
          {markers.map(({ key, point, venues }) => (
            <Marker key={key} position={point.position} icon={defaultIcon} alt={venues.map(place => place.name).join(', ')}>
              <PlacePopup venues={venues} chooseMap={chooseMap} openCard={openCard} />
            </Marker>
          ))}
        </MapContainer>
      </div>
      <Sheet open={Boolean(selected)} inactive={Boolean(mapCoordinates)} title="Карточка места" onClose={back}
        footer={<Button fullWidth onClick={back}>Вернуться к карте</Button>}>
        {selected && <PlaceCard place={selected} chooseMap={chooseMap} tabIndex={0} />}
      </Sheet>
      <MapLinks coordinates={mapCoordinates} onClose={back} />
    </Modal>
  );
};

export default MapView;
