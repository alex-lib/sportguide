import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import WebApp from '@twa-dev/sdk';
import { apiService } from '../services/api.js';
import { DISTRICTS, SUBDISTRICTS, PLACE_TYPES, SPORT_TYPES, SEX_OPTIONS, OUTDOOR_OPTIONS } from '../constants/filters.js';
import { Page, PageHeader, Button, Card, Field, FieldRow, Input, Textarea, Select, ErrorBanner, Icon } from '../ui';
import './CatalogSubmission.css';

const titles = { coaches: 'Анкета тренера', places: 'Новое место', events: 'Новое событие' };
const labels = { coaches: 'К тренерам', places: 'К местам', events: 'К событиям' };

const Text = ({ name, label, rows, options, required = true, ...props }) => {
  const Control = options ? Select : rows ? Textarea : Input;
  return <Field label={label}>
    <Control aria-label={label} name={name} rows={rows} required={required} {...props}>
      {options ? <>
        <option value="">{required ? 'Выберите' : 'Не указан'}</option>
        {options.map(option => <option key={option.value} value={option.value}>{option.label}</option>)}
      </> : undefined}
    </Control>
  </Field>;
};

const WorkPlaces = () => {
  const [query, setQuery] = useState('');
  const [places, setPlaces] = useState([]);
  const [chosen, setChosen] = useState([]);
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    let active = true;
    if (!query.trim()) return;
    const timer = setTimeout(() => {
      apiService.getPlaces({ search: query.trim(), page: 0, size: 8 })
        .then(data => { if (active) setPlaces(data.list || []); })
        .catch(() => { if (active) setFailed(true); });
    }, 300);
    return () => { active = false; clearTimeout(timer); };
  }, [query]);
  return <>
    <Field label="Места работы">
      <Input type="search" aria-label="Найти зал" placeholder="Найти зал в каталоге" value={query}
        onChange={event => { setQuery(event.target.value); setFailed(false); setPlaces([]); }} />
    </Field>
    {failed && <p className="catalog-hint">Поиск недоступен. Впишите залы вручную.</p>}
    <div className="submission-locations">
      {chosen.map(place => <div key={place.id}>
        <input type="hidden" name="workPlaceIds" value={place.id} />
        <button type="button" onClick={() => setChosen(chosen.filter(p => p.id !== place.id))} aria-label={`Убрать ${place.name}`}>
          <span>{place.name}<small>{place.address}</small></span><Icon name="x" size={18} />
        </button>
      </div>)}
      {places.filter(place => !chosen.some(p => p.id === place.id)).map(place =>
        <button key={place.id} type="button" disabled={chosen.length >= 10}
          onClick={() => { setChosen([...chosen, place]); setQuery(''); setPlaces([]); }}>
          <span>{place.name}<small>{place.address}</small></span><Icon name="plus" size={18} />
        </button>)}
    </div>
    <Text name="otherWorkPlaces" label="Если зала нет в каталоге" rows={3} required={!chosen.length}
      maxLength={500} placeholder="Название и адрес каждого зала с новой строки" />
  </>;
};

const CoachFields = () => {
  const username = WebApp.initDataUnsafe?.user?.username;
  return <>
    <Text name="name" label="Имя для анкеты" maxLength={100} autoComplete="name" />
    <Text name="username" label="Ваш Telegram" defaultValue={username ? '@' + username : ''}
      pattern="@[a-zA-Z0-9_]{5,32}" maxLength={33} placeholder="@username" autoCapitalize="none" />
    <FieldRow>
      <Text name="age" label="Возраст" type="number" min={18} max={120} inputMode="numeric" placeholder="От 18 лет" />
      <Text name="sex" label="Пол" options={SEX_OPTIONS} />
    </FieldRow>
    <Text name="phoneNumber" label="Телефон для связи" type="tel" placeholder="+79991234567"
      pattern="[+]7[0-9]{10}" title="Укажите номер в формате +79991234567 без пробелов" maxLength={12} />
    <fieldset className="submission-sports">
      <legend>Виды спорта · можно несколько</legend>
      {SPORT_TYPES.map(sport => <label key={sport.value}>
        <input type="checkbox" name="sportTypes" value={sport.value} />
        <span><Icon name={sport.icon} size={16} />{sport.label}</span>
      </label>)}
    </fieldset>
    <Text name="yearsOfExperience" label="Опыт тренерской работы, лет" type="number" min={0} max={100} inputMode="numeric" />
    <Text name="education" label="Образование" rows={4} maxLength={800}
      placeholder="Учебное заведение, специальность, профильные курсы и сертификаты" />
    <Text name="description" label="О себе" rows={5} maxLength={700}
      placeholder="Ваша специализация, с кем работаете, какие задачи помогаете решить и как проходят занятия" />
    <WorkPlaces />
  </>;
};

const LocationFields = ({ event }) => {
  const today = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Europe/Moscow' }).format(new Date());
  return <>
    <Text name="name" label="Название" maxLength={255} />
    {event ? <>
      <FieldRow className="schedule-row">
        <Text name="date" label="Дата" type="date" min={today} />
        <Text name="time" label="Время, если известно" type="time" required={false} />
      </FieldRow>
      <Text name="placeName" label="Место проведения" maxLength={255} />
    </> : <>
      <Text name="placeType" label="Категория места" options={PLACE_TYPES} />
      <Text name="outdoor" label="Расположение" options={OUTDOOR_OPTIONS} />
    </>}
    <Text name="district" label="Район" options={DISTRICTS.filter(d => d.value !== 'ALL_DISTRICTS')} />
    {!event && <Text name="subdistrict" label="Подрайон, если известен" required={false}
      options={SUBDISTRICTS.filter(d => d.value !== 'ALL_SUBDISTRICTS')} />}
    <Text name="address" label="Адрес" maxLength={255} placeholder="Улица и номер дома" />
    <Text name="coordinates" label="Координаты, если известны" required={false} maxLength={100} placeholder="51.65, 39.15" />
    <Text name="description" label="Описание" rows={5} maxLength={1500} />
    <Text name={event ? 'link' : 'webSite'} label={event ? 'Ссылка на событие, если есть' : 'Сайт, если есть'}
      type="url" required={false} maxLength={600} placeholder="https://…" />
  </>;
};

async function preparePhoto(file) {
  const src = URL.createObjectURL(file);
  try {
    const image = new Image();
    image.src = src;
    await image.decode();
    const canvas = document.createElement('canvas');
    const scale = Math.min(1, 1500 / Math.max(image.naturalWidth, image.naturalHeight));
    canvas.width = Math.round(image.naturalWidth * scale);
    canvas.height = Math.round(image.naturalHeight * scale);
    const ctx = canvas.getContext('2d');
    ctx.fillStyle = '#fff';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    ctx.drawImage(image, 0, 0, canvas.width, canvas.height);
    for (const quality of [0.88, 0.72, 0.52]) {
      const photo = await new Promise(resolve => canvas.toBlob(resolve, 'image/jpeg', quality));
      if (photo && photo.size <= 900000) return photo;
    }
    throw new Error();
  } finally { URL.revokeObjectURL(src); }
}

const CatalogSubmission = ({ catalog }) => {
  const navigate = useNavigate();
  const isCoach = catalog === 'coaches';
  const isEvent = catalog === 'events';
  const [photo, setPhoto] = useState(null);
  const [preview, setPreview] = useState('');
  const [preparing, setPreparing] = useState(false);
  const [saving, setSaving] = useState(false);
  const [done, setDone] = useState(false);
  const [error, setError] = useState('');
  const pending = useRef(false);

  useEffect(() => {
    const url = photo ? URL.createObjectURL(photo) : '';
    setPreview(url);
    return () => { if (url) URL.revokeObjectURL(url); };
  }, [photo]);

  const choosePhoto = async e => {
    const file = e.target.files?.[0];
    setError(''); setPhoto(null);
    if (!file) return;
    setPreparing(true);
    try { setPhoto(await preparePhoto(file)); }
    catch { setError('Не удалось подготовить фото. Выберите другое изображение.'); }
    finally { setPreparing(false); }
  };

  const submit = async e => {
    e.preventDefault();
    if (pending.current || (!isEvent && !photo)) return;
    const fields = new FormData(e.currentTarget);
    const data = Object.fromEntries([...fields].map(([key, value]) => [key, value.trim() || null]));
    if (isCoach) {
      data.sportTypes = fields.getAll('sportTypes');
      data.workPlaceIds = fields.getAll('workPlaceIds').map(Number);
      data.age = Number(data.age);
      data.yearsOfExperience = Number(data.yearsOfExperience);
      if (!data.sportTypes.length) return setError('Выберите хотя бы один вид спорта.');
      if (data.yearsOfExperience > data.age) return setError('Опыт работы не может превышать возраст.');
    } else if (!isEvent) data.outdoor = data.outdoor === 'true';
    pending.current = true;
    setSaving(true); setError('');
    try {
      await apiService.submitCatalog(catalog, data, photo);
      setDone(true);
      window.scrollTo(0, 0);
    } catch (failure) {
      const status = failure.response?.status;
      setError(status === 400 ? (failure.response.data?.error === 'Bad Request' || !failure.response.data?.error
        ? 'Проверьте поля, формат ссылки и координаты.' : failure.response.data.error)
        : 'Не удалось отправить заявку. Данные остались в форме. Попробуйте ещё раз.');
    } finally { pending.current = false; setSaving(false); }
  };

  return <>
    <PageHeader eyebrow="На проверку" title={titles[catalog]} />
    <Page>
      {done ? <Card className="submission-success">
        <h2 role="status">Заявка отправлена</h2>
        <p>Администратор проверит данные. Бот сообщит решение в Telegram.</p>
        <Button to={'/' + catalog} fullWidth replace>{labels[catalog]}</Button>
      </Card> : <form onSubmit={submit} className="submission-form">
        <fieldset disabled={saving}>
          {isCoach ? <CoachFields /> : <LocationFields event={isEvent} />}
          {!isEvent && <Field label={isCoach ? 'Фото тренера' : 'Фото места'}>
            <Input type="file" aria-label="Фото" required accept="image/jpeg,image/png,image/webp" disabled={preparing} onChange={choosePhoto} />
            {preparing && <p role="status">Подготавливаем фото…</p>}
            {preview && <img className="catalog-photo-preview" src={preview} alt="Ваше фото" />}
          </Field>}
          <p className="catalog-hint">{isCoach ? 'После одобрения фото, телефон и Telegram будут видны в анкете.' : 'После одобрения заявка появится в приложении.'} Решение придёт в Telegram.</p>
          {error && <div role="alert"><ErrorBanner>{error}</ErrorBanner></div>}
          <Button type="submit" fullWidth disabled={saving || preparing || (!isEvent && !photo)}>
            {saving ? 'Отправляем…' : 'Отправить на проверку'}
          </Button>
          <Button type="button" variant="ghost" fullWidth onClick={() => navigate('/' + catalog, { replace: true })}>Отмена</Button>
        </fieldset>
      </form>}
    </Page>
  </>;
};

export default CatalogSubmission;
