import { useNavigate } from 'react-router-dom';
import MapSwitch from './MapSwitch';
import { Advice } from '../components/Assistant';
import { useEffect, useMemo } from 'react';
import { MapContainer, Popup, ZoomControl } from 'react-leaflet';
import MapBackground from './MapBackground.jsx';
import PlaceMarkers from './PlaceMarkers.jsx';
import Icon from './Icon.jsx';
import Modal from './Modal.jsx';
import Sheet from './Sheet.jsx';
import Button from './Button.jsx';
import MapLocation from './MapLocation.jsx';
import { useUserLocation } from '../context/useUserLocation.js';
import { distanceBetween, formatDistance } from '../utils/location.js';
import MapLinks from './MapLinks.jsx';
import PlaceCard from '../components/PlaceCard.jsx';
import { placeMap } from '../utils/placeMap.js';
import { usePlaceMap } from './usePlaceMap.js';

const PlacePopup = ({ venues, point, chooseMap, openCard }) => {
  const { location } = useUserLocation();
  const first = venues[0];
  const multiple = venues.length > 1;
  const address = venues.every(place => place.address === first.address) && first.address;
  const title = place => address ? place.name.replace(` — ${address}`, '') : place.name;
  return (
    <Popup className="place-popup" minWidth={268} maxWidth={268} autoPanPadding={[12, 12]}>
      <div className="place-popup-venues">
        <strong>{multiple ? 'Выберите карточку' : title(first)}</strong>
        {address && <span>{address}</span>}
        {location && <span>{formatDistance(distanceBetween(location.position, point.position))} по прямой</span>}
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
        Открыть на другой карте
      </Button>
    </Popup>
  );
};

const MapView = ({ places, focusNearby = false, loading = false, error, onRetry }) => {
  const { map, openCard, mapCoordinates, chooseMap, back } = usePlaceMap();
  const { location } = useUserLocation();
  const navigate = useNavigate();
  const toList = map.fromHome ? () => navigate('/places', {replace: true}) : back;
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
      <Modal open title={map.place || map.coachId ? "Карта" : <MapSwitch map toggle={toList} />} hideCancel bodyClassName="map-modal-body">
        {loading ? <p role="status">Загружаем карту…</p> : error ? (
          <div><p role="alert">{error}</p><Button onClick={onRetry}>Повторить</Button></div>
        ) : <p role="status">По выбранным фильтрам нет мест с координатами.</p>}
      </Modal>
    );
  }

  const center = focusNearby && location ? location.position : [0, 1].map(axis =>
    markers.reduce((sum, marker) => sum + marker.point.position[axis], 0) / markers.length
  );

  return (
    <Modal open title={map.place || map.coachId ? "Карта" : <MapSwitch map toggle={toList} />} hideCancel bodyClassName="map-modal-body">
      <div className="map-container">
        {!selected && !mapCoordinates && <Advice className="sg-pin" ids="markers" />}
        <MapContainer center={center} zoom={markers.length === 1 ? 15 : 14} minZoom={2} maxZoom={19} zoomAnimation={false} zoomControl={false} attributionControl={false}
          style={{ height: '100%', width: '100%' }}>
          <MapBackground />
          <MapLocation />
          <ZoomControl position="bottomright" zoomInTitle="Приблизить" zoomOutTitle="Отдалить" />
          <PlaceMarkers markers={markers}>
            {({ point, venues }) => (
              <PlacePopup point={point} venues={venues} chooseMap={chooseMap} openCard={openCard} />
            )}
          </PlaceMarkers>
        </MapContainer>
      </div>
      <Sheet open={Boolean(selected)} title="Карточка места" onClose={back}
        footer={<Button fullWidth onClick={back}>Вернуться к карте</Button>}>
        {selected && <PlaceCard place={selected} tabIndex={0} />}
      </Sheet>
      <MapLinks coordinates={mapCoordinates} onClose={back} />
    </Modal>
  );
};

export default MapView;
