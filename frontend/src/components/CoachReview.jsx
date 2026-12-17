import { useEffect, useState } from 'react';
import { Button, Icon, Sheet } from '../ui';
import { apiService } from '../services/api';
import { SPORT_TYPES } from '../constants/filters';

function ReviewContent({ request }) {
  const { data, original, replacePhoto, workPlaces } = request;
  const [src, setSrc] = useState('');
  useEffect(() => {
    let url;
    let active = true;
    apiService
      .reviewPhoto(request.id)
      .then((blob) => {
        if (active) {
          url = URL.createObjectURL(blob);
          setSrc(url);
        }
      })
      .catch(() => {
        if (active) setSrc(null);
      });
    return () => {
      active = false;
      if (url) URL.revokeObjectURL(url);
    };
  }, [request.id]);
  const items = (c) => ({
    Имя: c.name,
    Telegram: c.username || '@' + c.telegramUsername,
    Телефон: c.phoneNumber || 'Не указан',
    Возраст: c.age,
    Пол: { MALE: 'Мужской', FEMALE: 'Женский' }[c.sex] || c.sex,
    'Виды спорта': c.sportTypes.map((x) => SPORT_TYPES.find((t) => t.value === x)?.label || x).join(', '),
    'Опыт, лет': c.yearsOfExperience,
    Образование: c.education,
    'О себе': c.description,
    'Места работы': [...c.workPlaces.map((p) => p.name + ' · ' + p.address), c.otherWorkPlaces]
      .filter(Boolean)
      .join('\n'),
  });
  const before = original ? items({ ...original.data, workPlaces: original.workPlaces }) : {};
  const fields = Object.entries(items({ ...data, workPlaces }));
  const changed = ([key, value]) => original && before[key] !== value;
  return (
    <div className="review-body">
      {src ? (
        <img alt="Фото для публикации" src={src} />
      ) : (
        <p>{src === null ? 'Фото не загрузилось' : 'Загружаем фото…'}</p>
      )}
      <h3>{original ? original.data.name : data.name}</h3>
      {replacePhoto && original && <small>Тренер заменил фото</small>}
      <dl>
        {fields
          .sort((a, b) => Number(!!changed(b)) - Number(!!changed(a)))
          .map(([key, value]) => (
            <div key={key}>
              <dt>{key}</dt>
              <dd className={changed([key, value]) ? 'changed' : ''}>
                {changed([key, value]) && <del>{before[key]}</del>}
                {value}
              </dd>
            </div>
          ))}
      </dl>
    </div>
  );
}

export default function CoachReview({ onChange }) {
  const [active, setActive] = useState(null);
  const [error, setError] = useState('');
  const [requests, setRequests] = useState([]);
  const [reject, setReject] = useState(false);
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [reload, setReload] = useState(0);
  useEffect(() => {
    let active = true;
    apiService
      .coachReviews()
      .then((list) => {
        if (active && Array.isArray(list)) setRequests(list);
      })
      .catch(() => {
        if (active) setError('Не удалось загрузить заявки');
      });
    return () => {
      active = false;
    };
  }, [reload]);
  const close = () => {
    setActive(null);
    setError('');
    setReason('');
    setReject(false);
  };
  const decide = async (approve) => {
    if (busy) return;
    if (!approve && !reject) {
      setReject(true);
      return;
    }
    if (!approve && !reason.trim()) {
      setError('Укажите причину отказа');
      return;
    }
    setBusy(true);
    try {
      await apiService.decideCoach(active.id, approve, approve ? null : reason.trim());
      close();
      setRequests((list) => list.filter((r) => r.id !== active.id));
      onChange();
    } catch (e) {
      if (e.response?.status === 409) {
        close();
        setReload((n) => n + 1);
      } else setError(e.response?.data?.error || 'Не удалось обработать заявку');
    } finally {
      setBusy(false);
    }
  };
  if (!requests.length)
    return error ? (
      <button
        className="btn btn-tint"
        onClick={() => {
          setError('');
          setReload((n) => n + 1);
        }}
      >
        {error}. Повторить
      </button>
    ) : null;
  return (
    <>
      <div className="moderation">
        {requests.map((r) => (
          <button type="button" key={r.id} onClick={() => setActive(r)}>
            <Icon name="user" size={22} />
            <span>
              <small>{r.coachId ? 'Изменения в анкете' : 'Новая анкета'}</small>
              <strong>{r.original?.data.name || r.data.name}</strong>
            </span>
            <Icon name="chevron-right" size={18} />
          </button>
        ))}
      </div>
      <Sheet
        title={active?.coachId ? 'Изменения в анкете' : 'Новая анкета'}
        open={!!active}
        onClose={() => !busy && close()}
        footer={
          <div className="review-actions">
            <Button disabled={busy} onClick={() => (reject ? setReject(false) : decide(true))}>
              {reject ? 'Назад' : 'Одобрить'}
            </Button>
            <Button disabled={busy} variant="danger" onClick={() => decide(false)}>
              Отклонить
            </Button>
            <Button disabled={busy} variant="tint" className="btn-close" aria-label="Закрыть" onClick={close}>
              <Icon name="x" size={18} />
            </Button>
          </div>
        }
      >
        {reject ? (
          <label>
            Причина отказа
            <textarea className="input" value={reason} onChange={(e) => setReason(e.target.value)} maxLength={1000} />
          </label>
        ) : (
          active && <ReviewContent request={active} />
        )}
        {error && <p role="alert">{error}</p>}
      </Sheet>
    </>
  );
}
