import { Advice } from '../components/Assistant';
import preparePhoto from '../utils/preparePhoto';
import PhotoField from '../components/PhotoField.jsx';
import { useEffect, useRef, useState } from 'react';
import { useNavigate, useParams, useLocation } from 'react-router-dom';
import WebApp from '@twa-dev/sdk';
import { apiService } from '../services/api.js';
import CoordinatesField from '../components/CoordinatesField.jsx';
import {
  DISTRICTS,
  SUBDISTRICTS,
  PLACE_TYPES,
  SPORT_TYPES,
  SEX_OPTIONS,
  OUTDOOR_OPTIONS,
} from '../constants/filters.js';
import { Page, PageHeader, Button, Loading, Field, FieldRow, Input, Textarea, Select, ErrorBanner, Icon } from '../ui';
import './CatalogSubmission.css';

const titles = { coaches: 'Анкета тренера', places: 'Новое место', events: 'Новое событие' };
const labels = { coaches: 'К тренерам', places: 'К местам', events: 'К событиям' };

const Text = ({ name, label, rows, options, required = true, ...props }) => {
  const Control = options ? Select : rows ? Textarea : Input;
  return (
    <Field label={label}>
      <Control aria-label={label} name={name} rows={rows} required={required} {...props}>
        {options ? (
          <>
            <option value="">{required ? 'Выберите' : 'Не указан'}</option>
            {options.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </>
        ) : undefined}
      </Control>
    </Field>
  );
};

const WorkPlaces = ({ coach, admin }) => {
  const [query, setQuery] = useState('');
  const [places, setPlaces] = useState([]);
  const [chosen, setChosen] = useState(coach?.workPlaces || []);
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    let active = true;
    if (!query.trim()) return;
    const timer = setTimeout(() => {
      apiService
        .getPlaces({ search: query.trim(), page: 0, size: 8 })
        .then((data) => {
          if (active) setPlaces(data.list || []);
        })
        .catch(() => {
          if (active) setFailed(true);
        });
    }, 300);
    return () => {
      active = false;
      clearTimeout(timer);
    };
  }, [query]);
  return (
    <>
      <Field label="Места работы">
        <Input
          type="search"
          aria-label="Найти зал"
          placeholder="Найти зал в каталоге"
          value={query}
          onChange={(event) => {
            setQuery(event.target.value);
            setFailed(false);
            setPlaces([]);
          }}
        />
      </Field>
      {failed && <p className="catalog-hint">Поиск недоступен. Попробуйте ещё раз.</p>}
      <div className="submission-locations">
        {chosen.map((place) => (
          <div key={place.id}>
            <input type="hidden" name="workPlaceIds" value={place.id} />
            <button
              type="button"
              onClick={() => setChosen(chosen.filter((p) => p.id !== place.id))}
              aria-label={`Убрать ${place.name}`}
            >
              <span>
                {place.name}
                <small>{place.address}</small>
              </span>
              <Icon name="x" size={18} />
            </button>
          </div>
        ))}
        {places
          .filter((place) => !chosen.some((p) => p.id === place.id))
          .map((place) => (
            <button
              key={place.id}
              type="button"
              disabled={chosen.length >= 10}
              onClick={() => {
                setChosen([...chosen, place]);
                setQuery('');
                setPlaces([]);
              }}
            >
              <span>
                {place.name}
                <small>{place.address}</small>
              </span>
              <Icon name="plus" size={18} />
            </button>
          ))}
      </div>
      {!admin && (
        <Text
          defaultValue={coach?.otherWorkPlaces || ''}
          name="otherWorkPlaces"
          label="Если зала нет в каталоге"
          rows={3}
          required={!chosen.length}
          maxLength={500}
          placeholder="Название и адрес каждого зала с новой строки"
        />
      )}
    </>
  );
};

const CoachFields = ({ coach, admin }) => {
  const username = coach?.username?.replace(/^@/, '') || (!admin && WebApp.initDataUnsafe?.user?.username);
  const sex = coach ? (['Женский', 'Женщина', 'FEMALE'].includes(coach.sex) ? 'FEMALE' : 'MALE') : '';
  return (
    <>
      <Text name="name" defaultValue={coach?.name} label="Имя для анкеты" maxLength={100} autoComplete="name" />
      <Text
        name="username"
        label={admin ? 'Telegram тренера' : 'Ваш Telegram'}
        defaultValue={username ? '@' + username : ''}
        pattern="@[a-zA-Z0-9_]{5,32}"
        maxLength={33}
        placeholder="@username"
        autoCapitalize="none"
      />
      <FieldRow>
        <Text
          defaultValue={coach?.age}
          name="age"
          label="Возраст"
          type="number"
          min={18}
          max={120}
          inputMode="numeric"
          placeholder="От 18 лет"
        />
        <Text defaultValue={sex} name="sex" label="Пол" options={SEX_OPTIONS} />
      </FieldRow>
      <Text
        name="phoneNumber"
        label="Телефон для связи"
        type="tel"
        defaultValue={coach?.phoneNumber || ''}
        placeholder="+79991234567"
        pattern="[+]7[0-9]{10}"
        title="Укажите номер в формате +79991234567 без пробелов"
        maxLength={12}
      />
      <fieldset className="submission-sports">
        <legend>Виды спорта · можно несколько</legend>
        {SPORT_TYPES.map((sport) => (
          <label key={sport.value}>
            <input
              type="checkbox"
              name="sportTypes"
              defaultChecked={!!coach?.sportTypes?.includes(sport.value)}
              value={sport.value}
            />
            <span>
              <Icon name={sport.icon} size={16} />
              {sport.label}
            </span>
          </label>
        ))}
      </fieldset>
      <Text
        defaultValue={coach?.yearsOfExperience}
        name="yearsOfExperience"
        label="Опыт тренерской работы, лет"
        type="number"
        min={0}
        max={100}
        inputMode="numeric"
      />
      <Text
        defaultValue={coach?.education}
        name="education"
        label="Образование"
        rows={4}
        maxLength={800}
        placeholder="Учебное заведение, специальность, профильные курсы и сертификаты"
      />
      <Text
        defaultValue={coach?.description}
        name="description"
        label="О себе"
        rows={5}
        maxLength={700}
        placeholder="Ваша специализация, с кем работаете, какие задачи помогаете решить и как проходят занятия"
      />
      <WorkPlaces coach={coach} admin={admin} />
      {admin && !coach && (
        <Text
          name="monthsForSubscriptionToBeCoach"
          label="Срок публикации, месяцев"
          type="number"
          inputMode="numeric"
          min={1}
          max={120}
          step={1}
          defaultValue={120}
        />
      )}
    </>
  );
};

const LocationFields = ({ event }) => {
  const today = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Europe/Moscow' }).format(new Date());
  return (
    <>
      <Text name="name" label="Название" maxLength={255} />
      {event ? (
        <>
          <FieldRow className="schedule-row">
            <Text name="date" label="Дата" type="date" min={today} />
            <Text name="time" label="Время" type="time" />
          </FieldRow>
          <Text name="placeName" label="Место проведения" maxLength={255} />
        </>
      ) : (
        <>
          <Text name="placeType" label="Категория места" options={PLACE_TYPES} />
          <Text name="outdoor" label="Расположение" options={OUTDOOR_OPTIONS} />
        </>
      )}
      <Text name="district" label="Район" options={DISTRICTS.filter((d) => d.value !== 'ALL_DISTRICTS')} />
      {!event && (
        <Text
          name="subdistrict"
          label="Подрайон, если известен"
          required={false}
          options={SUBDISTRICTS.filter((d) => d.value !== 'ALL_SUBDISTRICTS')}
        />
      )}
      <Text name="address" label="Адрес" maxLength={255} placeholder="Улица и номер дома" />
      {!event && <CoordinatesField />}
      <Text name="description" label="Описание" rows={5} maxLength={1500} />
      <Text
        name={event ? 'link' : 'webSite'}
        label={event ? 'Ссылка на событие, если есть' : 'Сайт, если есть'}
        type="url"
        required={false}
        maxLength={600}
        placeholder="https://…"
      />
    </>
  );
};

const CatalogSubmission = ({ catalog, editing = false }) => {
  const { id } = useParams();
  const [admin, setAdmin] = useState(null);
  const [coach, setCoach] = useState(null);
  const [failed, setFailed] = useState(false);
  const [attempt, retry] = useState(0);
  const [savedPhoto, setSavedPhoto] = useState('');
  const fromProfile = useLocation().state?.returnTo === 'profile';
  const returnPath = editing && fromProfile ? '/coaches/' + id : '/' + catalog;
  const [useExisting, setExisting] = useState(true);
  const existing = useExisting && savedPhoto;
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
    return () => {
      if (url) URL.revokeObjectURL(url);
    };
  }, [photo]);

  useEffect(() => {
    let active = true;
    let url;
    setFailed(false);
    setAdmin(null);
    setCoach(null);
    setSavedPhoto('');
    const init = async () => {
      if (editing) {
        const profile = await apiService.getMyCoachForm(id);
        if (!active) return;
        setCoach({ ...profile.data, workPlaces: profile.workPlaces, version: profile.version });
        setAdmin(false);
        if (profile.photoUrl) {
          try {
            const blob = await apiService.getCatalogPhoto('coaches', profile.photoUrl);
            if (active) {
              url = URL.createObjectURL(blob);
              setSavedPhoto(url);
            }
          } catch {
            if (active) setError('Не удалось загрузить фото. Выберите новое или откройте форму ещё раз.');
          }
        }
      } else {
        const permissions = isEvent
          ? await apiService.getEventPermissions()
          : await apiService.getCatalogPermissions(catalog);
        if (active) setAdmin((isEvent ? permissions.canEdit : permissions.canManage) === true);
      }
    };
    init().catch(() => {
      if (active) setFailed(true);
    });
    return () => {
      active = false;
      if (url) URL.revokeObjectURL(url);
    };
  }, [catalog, editing, id, isEvent, attempt]);

  if (failed)
    return (
      <Page>
        <ErrorBanner>Нет доступа или не удалось загрузить форму.</ErrorBanner>
        <Button onClick={() => retry((n) => n + 1)}>Повторить</Button>
        <Button to={returnPath}>Назад</Button>
      </Page>
    );
  if (admin == null) return <Loading />;
  const choosePhoto = async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setError('');
    setPhoto(null);
    setPreparing(true);
    try {
      setPhoto(await preparePhoto(file));
      setExisting(false);
    } catch {
      setError('Не удалось подготовить фото. Выберите другое изображение.');
    } finally {
      setPreparing(false);
    }
  };

  const submit = async (e) => {
    e.preventDefault();
    if (pending.current || (!isEvent && !photo && !existing)) return;
    const fields = new FormData(e.currentTarget);
    const data = Object.fromEntries([...fields].map(([key, value]) => [key, value.trim() || null]));
    if (isCoach) {
      const selected = fields.getAll('sportTypes');
      const previous = coach?.sportTypes || [];
      data.sportTypes = [
        ...previous.filter((x) => selected.includes(x)),
        ...selected.filter((x) => !previous.includes(x)),
      ];
      data.workPlaceIds = fields.getAll('workPlaceIds').map(Number);
      if (!data.workPlaceIds.length && !data.otherWorkPlaces)
        return setError(
          admin ? 'Выберите хотя бы один зал из каталога.' : 'Выберите зал или укажите его название и адрес.'
        );
      if (admin) data.monthsForSubscriptionToBeCoach = Number(data.monthsForSubscriptionToBeCoach);
      data.age = Number(data.age);
      data.yearsOfExperience = Number(data.yearsOfExperience);
      if (!data.sportTypes.length) return setError('Выберите хотя бы один вид спорта.');
      if (data.yearsOfExperience > data.age) return setError('Опыт работы не может превышать возраст.');
    } else if (!isEvent) data.outdoor = data.outdoor === 'true';
    pending.current = true;
    setSaving(true);
    setError('');
    try {
      await apiService.submitCatalog(catalog, data, photo, { admin, id: editing ? id : null, version: coach?.version });
      if (admin) {
        navigate('/' + catalog, { replace: true });
        return;
      }
      setDone(true);
      window.scrollTo(0, 0);
    } catch (failure) {
      const status = failure.response?.status;
      const detail = failure.response?.data?.error;
      const hint = catalog === 'places' ? 'Проверьте поля, формат ссылки и координаты.' : 'Проверьте заполнение полей.';
      setError(
        failure.userMessage ||
          (status === 400
            ? detail && detail !== 'Bad Request'
              ? detail
              : hint
            : 'Не удалось отправить заявку. Данные остались в форме. Попробуйте ещё раз.')
      );
    } finally {
      pending.current = false;
      setSaving(false);
    }
  };

  return (
    <>
      <PageHeader
        className="form-header"
        title={done ? 'Заявка отправлена' : editing ? 'Моя анкета' : titles[catalog]}
      />
      <Page>
        {done ? (
          <Advice
            ids="sent"
            repeat
            actions={{ sent: () => navigate(returnPath, { replace: true }) }}
            fallback={
              <Button to={returnPath} fullWidth replace>
                {labels[catalog]}
              </Button>
            }
          />
        ) : (
          <form onSubmit={submit} className="submission-form">
            <fieldset className="form-fields" disabled={saving}>
              {isCoach ? <CoachFields coach={coach} admin={admin} /> : <LocationFields event={isEvent} />}
              {!isEvent && (
                <Field label={isCoach ? 'Фото тренера' : 'Фото места'}>
                  <PhotoField
                    preview={preview || existing}
                    preparing={preparing}
                    choose={choosePhoto}
                    reset={() => {
                      setExisting(false);
                      setPhoto(null);
                      setError('');
                    }}
                  />
                </Field>
              )}
              {error && (
                <div role="alert">
                  <ErrorBanner>{error}</ErrorBanner>
                </div>
              )}
              <Button type="submit" fullWidth disabled={saving || preparing || (!isEvent && !photo && !existing)}>
                {saving ? 'Отправляем…' : admin ? 'Опубликовать' : 'Отправить'}
              </Button>
              <Button type="button" variant="ghost" fullWidth onClick={() => navigate(returnPath, { replace: true })}>
                Отмена
              </Button>
            </fieldset>
          </form>
        )}
      </Page>
    </>
  );
};

export default CatalogSubmission;
