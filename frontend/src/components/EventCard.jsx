import ScheduleFacts from './ScheduleFacts';
import Description from './Description';
import { CatalogActions } from './CatalogAdmin';
import { Card, CardTitle, Button } from '../ui';

export default function EventCard({ event, canEdit, onDeleted }) {
  const details = /^https?:\/\//i.test(event.link) && (
    <Button
      href={event.link}
      target="_blank"
      rel="noopener noreferrer"
      variant="warm"
      fullWidth
      className="event-card-open"
    >
      Подробнее
    </Button>
  );
  return (
    <Card className="event-card" data-testid="event-card" id={'event-' + event.id}>
      <CardTitle>{event.name}</CardTitle>
      <ScheduleFacts item={event} />
      <Description>{event.description}</Description>
      {canEdit && event.id != null ? (
        <div className="management">
          {details}
          <CatalogActions catalog="events" item={event} onDeleted={onDeleted} />
        </div>
      ) : (
        details
      )}
    </Card>
  );
}
