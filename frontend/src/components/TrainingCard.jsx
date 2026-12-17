import ScheduleFacts from './ScheduleFacts';
import { useState } from 'react';
import { Card, Icon, Button, sportIconName } from '../ui';
import { SPORT_TYPES } from '../constants/filters';

export default function TrainingCard({ training: t, onDelete, onEdit }) {
  const [expanded, setExpanded] = useState(false);
  const sport = SPORT_TYPES.find((x) => x.value === t.sportType)?.label || t.sportType;
  const glyph = <Icon name={sportIconName(sport)} size={18} />;
  const badge = (
    <span className="tc-sport">
      {glyph}
      {sport}
    </span>
  );
  const title = <h3>{t.title}</h3>;
  const copy = t.description ? <p className="tc-note">{t.description}</p> : null;
  const canManage = t.id != null && t.canManage === true;
  const actions = (
    <div className="tc-actions">
      {t.linkToChatWithCreator && (
        <Button
          size="sm"
          href={t.linkToChatWithCreator}
          target="_blank"
          rel="noopener noreferrer"
          data-testid="training-write"
        >
          <Icon name="message-circle" size={16} />
          Написать
        </Button>
      )}
      {canManage && (
        <>
          <Button
            variant="tint"
            size="sm"
            aria-label="Редактировать"
            onClick={() => onEdit(t)}
            data-testid="training-edit"
          >
            <Icon name="pencil" size={15} />
          </Button>
          <Button
            variant="danger"
            size="sm"
            aria-label="Удалить"
            onClick={() => onDelete(t.id)}
            data-testid="training-delete"
          >
            <Icon name="trash-2" size={15} />
          </Button>
        </>
      )}
    </div>
  );
  const toggle = (label) => (
    <button type="button" className="tc-fold" aria-expanded={expanded} onClick={() => setExpanded(!expanded)}>
      {expanded ? 'Свернуть описание' : label}
      <Icon name="chevron-down" size={16} />
    </button>
  );
  return (
    <Card className="tc" data-testid="training-card" id={'training-' + t.id}>
      {badge}
      {title}
      <ScheduleFacts item={t} />
      {copy && (
        <>
          {toggle('Развернуть описание')}
          {expanded && copy}
        </>
      )}
      {actions}
    </Card>
  );
}
