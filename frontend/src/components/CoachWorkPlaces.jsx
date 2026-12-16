import { usePlaceMap } from '../ui/usePlaceMap.js';
import { Button, CardText, Icon, MapView } from '../ui';

const CoachWorkPlaces = ({ coach, detailed = false, compact = false }) => {
  const { map, openMap } = usePlaceMap();
  const mapPlace = map?.coachId === coach.id && coach.workPlaces?.find(place => place.id === map.workPlaceId);
  return (
    <>
      {coach.workPlaces?.length > 0 ? (
        <div className={detailed ? 'coach-profile-workplaces' : compact ? 'coach-mini-workplaces' : undefined}
          style={detailed || compact ? undefined : { marginTop: '12px', display: 'flex', flexWrap: 'wrap', gap: '8px' }}>
          {coach.workPlaces.map((place) => (
            <Button key={place.id} variant="ghost" size="sm" onClick={() => openMap({ coachId: coach.id, workPlaceId: place.id })}
              fullWidth={detailed || compact} className={detailed ? 'coach-profile-place' : compact ? 'coach-mini-place' : ''}
              aria-label={`Показать ${place.name} на карте`}>
              {detailed ? <><span><strong>{place.name}</strong>{place.address && <small>{place.address}</small>}<em>Показать на карте</em></span><Icon name="chevron-right" size={18} /></> : compact ? <>
                <Icon name="map-pin" size={17} />
                <span><strong>{place.name}</strong>{place.address && <small>{place.address}</small>}</span>
                <Icon name="chevron-right" size={16} />
              </> : <><Icon name="map-pin" size={16} /> {place.name}</>}
            </Button>
          ))}
        </div>
      ) : coach.workPlacesNames?.length > 0 && (
        <CardText>{coach.workPlacesNames.join(', ')}</CardText>
      )}
      {coach.otherWorkPlaces && <CardText><span style={{ whiteSpace: 'pre-line', overflowWrap: 'anywhere' }}>{coach.otherWorkPlaces}</span></CardText>}
      {mapPlace && <MapView places={[mapPlace]} />}
    </>
  );
};

export default CoachWorkPlaces;
