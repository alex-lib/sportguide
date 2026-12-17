import { Icon } from '../ui';

const dateFormat = new Intl.DateTimeFormat('ru-RU', { day: 'numeric', month: 'long' });
const dayFormat = new Intl.DateTimeFormat('ru-RU', { weekday: 'long' });

export default function ScheduleFacts({ item }) {
  const { date, time, placeName, address, district } = item;
  const day = new Date(date + 'T12:00:00');
  const known = Number.isFinite(+day);
  const dateLabel = known ? dateFormat.format(day) + ' ' + day.getFullYear() : 'Дата уточняется';
  const timeLabel = time?.trim().replace(/^(\d{1,2}:\d{2}):\d{2}$/, '$1') || 'время уточняется';
  return (
    <dl className="event-card-facts schedule-facts">
      <div>
        <dt aria-label="Когда">
          <Icon name="calendar" size={18} aria-hidden="true" />
        </dt>
        <dd>
          <strong>
            {dateLabel}, {timeLabel.toLowerCase()}
          </strong>
          {known && <span>{dayFormat.format(day)}</span>}
        </dd>
      </div>
      {(placeName || address || district) && (
        <div>
          <dt aria-label="Где">
            <Icon name="map-pin" size={18} aria-hidden="true" />
          </dt>
          <dd>
            {placeName && <strong>{placeName}</strong>}
            {address && <span>{address}</span>}
            {district && <span>{district}</span>}
          </dd>
        </div>
      )}
    </dl>
  );
}
