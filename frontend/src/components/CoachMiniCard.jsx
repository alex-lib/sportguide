import { Link } from 'react-router-dom';
import { Card, CardTitle, Icon, Button } from '../ui';
import { SPORT_TYPES } from '../constants/filters.js';
import { pluralRu } from '../utils/plural.js';
import CatalogPhoto from './CatalogPhoto.jsx';
import { CatalogActions } from './CatalogAdmin.jsx';
import CoachWorkPlaces from './CoachWorkPlaces.jsx';

const CoachMiniCard = ({ coach, canManage, mine, onDeleted }) => {
  const specialties =
    coach.sportTypes?.map((type) => SPORT_TYPES.find((option) => option.value === type)?.label || type).join(' · ') ||
    coach.specialization;
  return (
    <Card className="coach-mini" data-testid="coach-card">
      <Link className="coach-profile-link coach-mini-header" to={`/coaches/${coach.id}`}>
        <CatalogPhoto
          catalog="coaches"
          photoUrl={coach.photoUrl}
          className="coach-mini-photo"
          alt={coach.name}
          fallback={
            <div className="coach-mini-photo coach-mini-placeholder">
              <Icon name="user" size={28} />
            </div>
          }
        />
        <div className="coach-mini-identity">
          <CardTitle className="coach-mini-name">{coach.name}</CardTitle>
          {specialties && <p className="coach-mini-specialties">{specialties}</p>}
          {coach.yearsOfExperience != null && (
            <p className="coach-mini-experience">
              <Icon name="award" size={14} />
              {coach.yearsOfExperience} {pluralRu(coach.yearsOfExperience, ['год', 'года', 'лет'])} опыта
            </p>
          )}
        </div>
      </Link>
      <CoachWorkPlaces coach={coach} compact />
      <div className="management">
        <Button to={`/coaches/${coach.id}`} variant="warm" fullWidth className="coach-mini-open">
          Открыть карточку
        </Button>
        {canManage && <CatalogActions catalog="coaches" item={coach} onDeleted={onDeleted} />}
        {!canManage && mine?.coachId != null && mine.coachId === coach.id && !mine.pending && (
          <Button
            to={`/coaches/${coach.id}/edit`}
            state={{ returnTo: 'coaches' }}
            variant="tint"
            size="sm"
            aria-label="Редактировать свою анкету"
            title="Редактировать свою анкету"
          >
            <Icon name="pencil" size={15} />
          </Button>
        )}
      </div>
    </Card>
  );
};

export default CoachMiniCard;
