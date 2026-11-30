import { Card, CardTitle, CardText, Icon, Button } from '../ui';

const EventCard = ({ event, canEdit }) => {
  // API dates are calendar dates in Voronezh, not UTC timestamps.
  const date = /^\d{4}-\d{2}-\d{2}$/.test(event.date || '') ? new Date(`${event.date}T12:00:00`) : null;
  const validDate = date && !Number.isNaN(date.getTime());
  const calendarDate = validDate ? date.toLocaleDateString('ru-RU', { day: 'numeric', month: 'long' }) : null;
  const weekday = validDate ? date.toLocaleDateString('ru-RU', { weekday: 'long' }) : null;
  const hasDetails = event.link && event.link !== '-';
  const time = event.time?.trim();
  // The API also supplies this placeholder when the stored time is null.
  const timeLabel = !time || time.toLowerCase() === 'время уточняется' ? 'время уточняется' : time;

  return (
    <Card className="event-card" data-tour="event-card">
      <CardTitle>{event.name}</CardTitle>
      <dl className="event-card-facts">
        <div className="event-card-fact">
          <dt>Когда</dt>
          <dd className="event-card-when">
            <p className="event-card-date">{validDate ? <>{calendarDate} <span>{date.getFullYear()}</span></> : 'Дата уточняется'}</p>
            {weekday && <p className="event-card-weekday">{weekday}</p>}
            <p className="event-card-time">{timeLabel}</p>
          </dd>
        </div>
        {(event.placeName || event.address || event.district) && <div className="event-card-fact">
          <dt>Где</dt>
          <dd className="event-card-location">
            {event.placeName && <strong>{event.placeName}</strong>}
            {event.address && <p>{event.address}</p>}
            {event.district && <p>{event.district}</p>}
          </dd>
        </div>}
      </dl>

      {event.description && (event.description.length > 180 ? (
        <details className="event-card-description">
          <summary>
            <span className="event-card-description-text">{event.description}</span>
            <span className="event-card-description-toggle"><span className="event-card-expand">Развернуть описание</span><span className="event-card-collapse">Свернуть описание</span><Icon name="chevron-down" size={15} /></span>
          </summary>
        </details>
      ) : <CardText className="event-card-description-text">{event.description}</CardText>)}

      {hasDetails && <Button href={event.link} target="_blank" rel="noopener noreferrer" variant="warm" fullWidth className="event-card-open" data-tour="event-details">
        Подробнее<Icon name="arrow-right" size={17} />
      </Button>}
      {canEdit && event.id != null && <Button to={`/events/${event.id}/edit`} variant="tint" size="sm" fullWidth>
        <Icon name="pencil" size={15} />Редактировать событие
      </Button>}
    </Card>
  );
};

export default EventCard;
