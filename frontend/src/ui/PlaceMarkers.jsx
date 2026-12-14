import { useMemo, useState } from 'react';
import { createPortal } from 'react-dom';
import { Marker, useMapEvents } from 'react-leaflet';
import { divIcon } from 'leaflet';
import { CircleDot, Disc3, Dumbbell, Footprints, Goal, LandPlot, PersonStanding, Swords, Table2, Target, Volleyball, Waves } from 'lucide-react';
import { PLACE_TYPES } from '../constants/filters.js';

// Merge only when the marker circles would overlap at this zoom.
const PIN_SIZE = 35;

const pins = {
  GYM: [Dumbbell, '#087e75'],
  FOOTBALL_FIELD: [Goal, '#238857'],
  BASKETBALL_FIELD: [CircleDot, '#e86b29'],
  SPORT_GROUND: [LandPlot, '#087e75'],
  SWIMMING_POOL: [Waves, '#188bc7'],
  TENNIS_COURT: [Target, '#699224'],
  MARTIAL_ARTS_HALL: [Swords, '#b65346'],
  VOLLEYBALL_FIELD: [Volleyball, '#db6933'],
  PADEL_COURT: [Disc3, '#647ac4'],
  PINGPONG_TABLE: [Table2, '#6e6db8'],
  RUNNING_PLACE: [Footprints, '#a660ab'],
  ICE_RING: [PersonStanding, '#377eb3'],
};

function pinStyle(type = '') {
  // The catalog API returns localized labels with emoji, while fixtures may use enum codes.
  const key = PLACE_TYPES.find(option => type.startsWith(option.label))?.value;
  if (type.startsWith('Зал для единоборств')) return pins.MARTIAL_ARTS_HALL;
  return pins[type] || pins[key] || pins.SPORT_GROUND;
}

function PlaceMarker({ group, map, children }) {
  const { point, venues, clustered } = group;
  const count = venues.length;
  const [Glyph, color] = pinStyle(venues[0].placeType);
  const title = clustered ? `Приблизить группу мест (${count})` : venues.map(place => place.name).join(', ');
  const icon = useMemo(() => {
    const html = document.createElement('span');
    html.dataset.count = count;
    return divIcon({ html, className: 'sport-marker', iconSize: [PIN_SIZE, PIN_SIZE], popupAnchor: [0, -16] });
  }, [count]);
  const events = clustered ? {
    click: () => map.setView(point.position, Math.min(map.getZoom() + 2, map.getMaxZoom())),
  } : undefined;
  return (
    <Marker position={point.position} title={title} icon={icon} eventHandlers={events}>
      {createPortal(clustered ? (
        <span className="sport-pin sport-cluster">{count}</span>
      ) : (
        <span className="sport-pin" style={{ '--pin': color }}>
          <Glyph size={19} />
          {count > 1 && <span className="sport-pin-count">{count}</span>}
        </span>
      ), icon.options.html)}
      {!clustered && children(group)}
    </Marker>
  );
}

// Group in world pixels so panning or changing the theme never moves a pin.
const PlaceMarkers = ({ markers, children }) => {
  const [zoom, setZoom] = useState(null);
  const map = useMapEvents({ zoomend: () => setZoom(map.getZoom()) });
  const level = zoom ?? map.getZoom();
  const groups = useMemo(() => {
    if (level >= map.getMaxZoom()) return markers;
    const result = [];
    for (const marker of markers) {
      const pixel = map.project(marker.point.position, level);
      const group = result.find(item => item.pixel.distanceTo(pixel) < PIN_SIZE);
      if (group) {
        group.clustered = true;
        group.venues.push(...marker.venues);
      } else {
        result.push({ ...marker, pixel, venues: [...marker.venues] });
      }
    }
    return result;
  }, [map, markers, level]);
  return groups.map(group => (
    <PlaceMarker key={group.key} group={group} map={map}>{children}</PlaceMarker>
  ));
};

export default PlaceMarkers;
