const MONTHS_RU = ['янв', 'фев', 'мар', 'апр', 'май', 'июн', 'июл', 'авг', 'сен', 'окт', 'ноя', 'дек'];

/**
 * DateBadge - compact day + short-month badge for event/training rows.
 * Falls back to a calendar glyph spot when the date can't be parsed.
 */
const DateBadge = ({ date, detailed = false, time }) => {
  let day = '—';
  let month = '';
  let year;
  let weekday;
  try {
    const d = new Date(date);
    if (!Number.isNaN(d.getTime())) {
      day = d.getDate();
      month = MONTHS_RU[d.getMonth()];
      year = d.getFullYear();
      weekday = d.toLocaleDateString('ru-RU', { weekday: 'long' });
    }
  } catch {
    /* keep fallback */
  }
  if (detailed) return (
    <div className="date-badge date-badge-detailed">
      <div className="date-badge-date">
        <span className="d">{day}</span>
        {month && <span className="m">{month}</span>}
        {year != null && <span className="date-badge-year">{year}</span>}
      </div>
      <span className="date-badge-weekday">{weekday || 'Дата уточняется'}</span>
      <span className="date-badge-time">{time || 'Время уточняется'}</span>
    </div>
  );
  return (
    <div className="date-badge">
      <span className="d">{day}</span>
      {month && <span className="m">{month}</span>}
    </div>
  );
};

export default DateBadge;
