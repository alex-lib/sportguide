import { Icon } from '../ui';
export default function Description({ children }) {
  if (!children) return null;
  return (
    <details className="event-card-description">
      <summary>
        <span className="event-card-description-toggle">
          <span className="event-card-expand">Развернуть описание</span>
          <span className="event-card-collapse">Свернуть описание</span>
          <Icon name="chevron-down" size={16} />
        </span>
      </summary>
      <p className="event-card-description-text">{children}</p>
    </details>
  );
}
