import Description from './Description';
import { useUserLocation } from '../context/useUserLocation.js';
import { distanceBetween, formatDistance } from '../utils/location.js';
import CatalogPhoto from './CatalogPhoto.jsx';
import { Card, CardTitle, PhotoPlaceholder, CardActions, Divider } from '../ui/Card.jsx';
import { Pill, MetaLine } from '../ui/Pills.jsx';
import Button from '../ui/Button.jsx';
import { placeMap } from '../utils/placeMap.js';

const PlaceCard = ({ place, onShowMap, children, ...props }) => {
  const outdoor = place.outdoor === true || place.outdoor === 'true' || /улиц/i.test(place.outdoor || '');
  const { location } = useUserLocation();
  const point = placeMap(place.coordinates);
  const canShowMap = point && onShowMap;
  const website = place.webSite && place.webSite !== '-' && place.webSite;
  return (
    <Card {...props}>
      <div className="place-image">
        <CatalogPhoto
          catalog="places"
          photoUrl={place.photoUrl}
          className="card-photo"
          alt={place.name}
          fallback={<PhotoPlaceholder icon="building-2" />}
        />
        {place.placeType && <span className="photo-tag">{place.placeType}</span>}
      </div>

      <div style={{ display: 'flex', alignItems: 'flex-start', gap: '8px' }}>
        <div style={{ flex: 1 }}>
          <CardTitle>{place.name}</CardTitle>
        </div>
        <Pill tone="brand" icon={outdoor ? 'land-plot' : 'building'}>
          {outdoor ? 'Улица' : 'Зал'}
        </Pill>
      </div>

      {(place.address || place.district) && (
        <MetaLine>
          <span className="place-address">
            {place.address && <span>{place.address}</span>}
            {place.district && <span>{place.district}</span>}
          </span>
        </MetaLine>
      )}

      {location && point && (
        <p className="place-distance">{formatDistance(distanceBetween(location.position, point.position))} по прямой</p>
      )}

      <Description>{place.description}</Description>

      {(canShowMap || website || children) && (
        <>
          <Divider />
          <CardActions>
            {canShowMap && (
              <Button size="sm" fullWidth onClick={onShowMap}>
                На карте
              </Button>
            )}
            {website && (
              <Button href={website} target="_blank" rel="noopener noreferrer" variant="warm" size="sm" fullWidth>
                Сайт
              </Button>
            )}
            {children}
          </CardActions>
        </>
      )}
    </Card>
  );
};

export default PlaceCard;
