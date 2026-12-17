import { Advice } from '../components/Assistant';
import { SettingsButton } from '../ui/Page';
import CatalogMore from '../components/CatalogMore';
import { useCatalog, useFocusItem } from '../components/useCatalog';
import TrainingCard from '../components/TrainingCard';
import { useState, useRef } from 'react';
import { apiService } from '../services/api.js';
import FilterPanel from '../components/FilterPanel.jsx';
import { DISTRICTS, SPORT_TYPES } from '../constants/filters.js';
import { scheduleForForm, toLocalISODate } from '../utils/date.js';
import WebApp from '@twa-dev/sdk';
import {
  Page,
  PageHeader,
  Button,
  Field,
  FieldRow,
  Input,
  Textarea,
  Select,
  Fab,
  Modal,
  EmptyState,
  SkeletonList,
} from '../ui';

const EMPTY_FORM = {
  title: '',
  description: '',
  date: '',
  time: '',
  sportType: '',
  placeName: '',
  district: '',
  address: '',
  phoneNumber: '',
};

const optionValue = (options, raw) => {
  const label = raw?.replace(/[^а-яёa-z0-9]+$/iu, '').toLowerCase();
  return options.find((option) => option.value === raw || option.label.toLowerCase() === label)?.value || '';
};

const JointTrainings = () => {
  const [sent, setSent] = useState(false);
  const [showForm, setShowForm] = useState(false);
  const [editingId, setEditingId] = useState(null);
  const [filter, setFilter] = useState({ date: null, sportType: [], district: null });
  const [formData, setFormData] = useState(EMPTY_FORM);
  const [searchText, setSearchText] = useState('');

  const openFilters = useRef(null);

  const filterParams = {};
  if (searchText) filterParams.search = searchText;
  if (filter.date) filterParams.date = filter.date;
  if (filter.sportType && filter.sportType.length > 0) filterParams.sportType = filter.sportType;
  if (filter.district) filterParams.district = filter.district;

  const feed = useCatalog('getJointTrainings', filterParams);
  const { list: trainings, initial: loading, error, reload: loadTrainings } = feed;
  useFocusItem('training', trainings);

  const handleFilterChange = (key, value) => {
    setFilter((prev) => ({ ...prev, [key]: value }));
  };

  const handleResetFilters = () => {
    setSearchText('');
    setFilter({ date: null, sportType: [], district: null });
  };

  const tomorrow = new Date();
  tomorrow.setDate(tomorrow.getDate() + 1);
  const filterConfig = [
    {
      type: 'chip',
      key: 'date',
      title: 'Дата',
      value: filter.date,
      options: [
        { value: toLocalISODate(new Date()), label: 'Сегодня' },
        { value: toLocalISODate(tomorrow), label: 'Завтра' },
      ],
    },
    { type: 'multiselect', key: 'sportType', title: 'Вид спорта', options: SPORT_TYPES, value: filter.sportType },
    { type: 'chip', key: 'district', title: 'Район', options: DISTRICTS, value: filter.district },
  ];

  const openCreate = () => {
    setSent(false);
    setFormData(EMPTY_FORM);
    setEditingId(null);
    setShowForm(true);
  };

  const closeForm = () => {
    setShowForm(false);
    setEditingId(null);
    setFormData(EMPTY_FORM);
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    const payload = { ...formData };
    if (payload.phoneNumber) {
      payload.phoneNumber = '+7' + payload.phoneNumber.replace(/\D/g, '');
    }
    try {
      const result = editingId
        ? await apiService.updateJointTraining(editingId, payload)
        : await apiService.createJointTraining(payload);
      setSent(result?.pending === true);
      closeForm();
      loadTrainings();
    } catch (error) {
      console.error('Failed to save training:', error);
      WebApp.showAlert('Ошибка при сохранении');
    }
  };

  const handleDelete = (id) => {
    WebApp.showConfirm('Удалить эту тренировку?', async (confirmed) => {
      if (!confirmed) return;
      try {
        await apiService.deleteJointTraining(id);
        WebApp.showAlert('Тренировка удалена');
        loadTrainings();
      } catch (error) {
        console.error('Failed to delete training:', error);
        WebApp.showAlert('Ошибка при удалении');
      }
    });
  };

  const handleEdit = (training) => {
    setFormData({
      title: training.title || '',
      description: training.description || '',
      ...scheduleForForm(training),
      sportType: optionValue(SPORT_TYPES, training.sportType),
      placeName: training.placeName || '',
      district: optionValue(DISTRICTS, training.district),
      address: training.address || '',
      phoneNumber: (training.phoneNumber || '').replace('+7', ''),
    });
    setEditingId(training.id || null);
    setShowForm(true);
  };

  const setField = (key) => (e) => setFormData((prev) => ({ ...prev, [key]: e.target.value }));

  return (
    <>
      <PageHeader title="Тренировки" action={<SettingsButton />} />
      <Page>
        <FilterPanel
          openRef={openFilters}
          filters={filterConfig}
          onFilterChange={handleFilterChange}
          onReset={handleResetFilters}
          searchPlaceholder="Поиск тренировок"
          search={searchText}
          onSearch={(e) => setSearchText(e.target.value)}
        />

        {!loading &&
          !error &&
          !showForm &&
          (sent ? (
            <Advice
              ids="sent"
              repeat
              actions={{ sent: () => setSent(false) }}
              onClose={() => setSent(false)}
              fallback={<p role="status">Заявка отправлена</p>}
            />
          ) : (
            trainings.length > 0 && <Advice ids="createtraining" actions={{ createtraining: openCreate }} />
          ))}

        {loading ? (
          <SkeletonList />
        ) : !error && trainings.length === 0 ? (
          <Advice
            ids={!sent && !showForm ? 'team' : null}
            repeat
            actions={{ team: openCreate }}
            fallback={
              <EmptyState
                icon="users"
                title="Пока нет тренировок"
                message="Создайте первую совместную тренировку или измените фильтры."
                action={<Button onClick={openCreate}>Создать тренировку</Button>}
              />
            }
          />
        ) : (
          <div className="catalog-grid">
            {trainings.map((training) => (
              <TrainingCard key={training.id} training={training} onEdit={handleEdit} onDelete={handleDelete} />
            ))}
          </div>
        )}
        <CatalogMore feed={feed} />
      </Page>

      {!showForm && <Fab label="Создать тренировку" onClick={openCreate} />}

      <Modal
        open={showForm}
        ambient
        title={editingId ? 'Редактировать' : undefined}
        bodyClassName={editingId ? '' : 'training-create'}
        onCancel={closeForm}
        footer={
          editingId && (
            <Button type="submit" form="jt-form" fullWidth>
              Сохранить
            </Button>
          )
        }
      >
        {!editingId && <PageHeader className="form-header" title="Совместная тренировка" />}
        <form id="jt-form" className={editingId ? '' : 'form-fields'} onSubmit={handleSubmit}>
          <Field label="Название">
            <Input type="text" value={formData.title} onChange={setField('title')} required />
          </Field>
          <Field label="Описание">
            <Textarea value={formData.description} onChange={setField('description')} required />
          </Field>
          <FieldRow className="schedule-row">
            <Field label="Дата">
              <Input type="date" value={formData.date} onChange={setField('date')} required />
            </Field>
            <Field label="Время">
              <Input
                type="time"
                step={formData.time.length > 5 ? 1 : 60}
                value={formData.time}
                onChange={setField('time')}
                required
              />
            </Field>
          </FieldRow>
          <Field label="Вид спорта">
            <Select value={formData.sportType} onChange={setField('sportType')} required>
              <option value="">Выберите вид спорта</option>
              {SPORT_TYPES.map((sport) => (
                <option key={sport.value} value={sport.value}>
                  {sport.label}
                </option>
              ))}
            </Select>
          </Field>
          <Field label="Место">
            <Input type="text" value={formData.placeName} onChange={setField('placeName')} required />
          </Field>
          <Field label="Район">
            <Select value={formData.district} onChange={setField('district')} required>
              <option value="">Выберите район</option>
              {DISTRICTS.map((district) => (
                <option key={district.value} value={district.value}>
                  {district.label}
                </option>
              ))}
            </Select>
          </Field>
          <Field label="Адрес">
            <Input type="text" value={formData.address} onChange={setField('address')} required />
          </Field>
          <Field label="Телефон">
            <div style={{ display: 'flex', alignItems: 'center', width: '100%' }}>
              <span
                style={{
                  fontSize: 'var(--text-md)',
                  color: 'var(--label-3)',
                  padding: '0 10px 0 14px',
                  border: '1px solid var(--fill-2)',
                  borderRight: 'none',
                  borderRadius: 'var(--radius-input) 0 0 var(--radius-input)',
                  height: '48px',
                  lineHeight: '48px',
                  userSelect: 'none',
                  background: 'var(--fill-2)',
                  display: 'flex',
                  alignItems: 'center',
                }}
              >
                +7
              </span>
              <Input
                type="tel"
                placeholder="XXXXXXXXXX"
                value={formData.phoneNumber}
                onChange={(e) => {
                  const digits = e.target.value.replace(/\D/g, '');
                  if (digits.length <= 10) {
                    setFormData((prev) => ({ ...prev, phoneNumber: digits }));
                  }
                }}
                style={{ borderLeft: 'none', borderRadius: '0 var(--radius-input) var(--radius-input) 0' }}
                required
              />
            </div>
          </Field>
          {!editingId && (
            <>
              <Button type="submit" fullWidth>
                Отправить
              </Button>
              <Button type="button" variant="ghost" fullWidth onClick={closeForm}>
                Отмена
              </Button>
            </>
          )}
        </form>
      </Modal>
    </>
  );
};

export default JointTrainings;
