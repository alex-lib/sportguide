import { Advice } from '../components/Assistant';
import { SettingsButton } from '../ui/Page';
import CatalogMore from '../components/CatalogMore';
import { useCatalog, useMyCoach } from '../components/useCatalog';
import CoachReview from '../components/CoachReview';
import { useNavigate } from 'react-router-dom';
import { useState, useRef } from 'react';
import CoachMiniCard from '../components/CoachMiniCard.jsx';
import './Coaches.css';
import { useCatalogPermissions } from '../components/CatalogAdmin.jsx';
import FilterPanel from '../components/FilterPanel.jsx';
import { SPORT_TYPES, SEX_OPTIONS } from '../constants/filters.js';
import { Page, PageHeader, Fab, Button, EmptyState, ErrorBanner, SkeletonList } from '../ui';
import { rangeError } from '../utils/filterRanges.js';

const Coaches = () => {
  const navigate = useNavigate();
  const canManage = useCatalogPermissions('coaches');
  const [filter, setFilter] = useState({
    sportTypes: [],
    age: {},
    sex: null,
    yearsOfExperience: {},
  });
  const [searchText, setSearchText] = useState('');

  const openFilters = useRef(null);

  const invalid = rangeError(filter.age, 18, 100) || rangeError(filter.yearsOfExperience, 0, 80);
  const mine = useMyCoach();
  const filterParams = {};
  if (searchText) filterParams.search = searchText;
  if (filter.sportTypes && filter.sportTypes.length > 0) filterParams.sportTypes = filter.sportTypes;
  if (filter.age.from != null) filterParams.ageFrom = filter.age.from;
  if (filter.age.to != null) filterParams.ageTo = filter.age.to;
  if (filter.sex) filterParams.sex = filter.sex;
  if (filter.yearsOfExperience.from != null) filterParams.experienceFrom = filter.yearsOfExperience.from;
  if (filter.yearsOfExperience.to != null) filterParams.experienceTo = filter.yearsOfExperience.to;

  const feed = useCatalog('getCoaches', filterParams, !invalid);
  const { list: coaches, initial: loading, error, reload: loadCoaches } = feed;

  const handleFilterChange = (key, value) => {
    setFilter((prev) => ({ ...prev, [key]: value }));
  };

  const handleResetFilters = () => {
    setSearchText('');
    setFilter({ sportTypes: [], age: {}, sex: null, yearsOfExperience: {} });
  };

  const filterConfig = [
    { type: 'multiselect', key: 'sportTypes', title: 'Вид спорта', options: SPORT_TYPES, value: filter.sportTypes },
    { type: 'chip', key: 'sex', title: 'Пол', options: SEX_OPTIONS, value: filter.sex },
    { type: 'range', key: 'age', title: 'Возраст', value: filter.age, min: 18, max: 100 },
    { type: 'range', key: 'yearsOfExperience', title: 'Опыт работы', value: filter.yearsOfExperience, min: 0, max: 80 },
  ];

  const noExperience = filter.yearsOfExperience.from == null && filter.yearsOfExperience.to == null;
  const setQuick = (sportTypes = [], yearsOfExperience = {}) =>
    setFilter((prev) => ({ ...prev, sportTypes, yearsOfExperience }));
  const quickFilters = [
    { label: 'Все', active: !filter.sportTypes.length && noExperience, onClick: () => setQuick() },
    {
      label: 'Фитнес',
      active: filter.sportTypes.length === 1 && filter.sportTypes[0] === 'FITNESS' && noExperience,
      onClick: () => setQuick(['FITNESS']),
    },
    {
      label: 'Опыт от 5 лет',
      active: !filter.sportTypes.length && filter.yearsOfExperience.from === 5 && filter.yearsOfExperience.to == null,
      onClick: () => setQuick([], { from: 5 }),
    },
  ];

  const create = () => navigate('/coaches/submit');
  const offer = !canManage && !mine?.coachId && !mine?.pending;
  const filtered =
    searchText || filter.sex || filter.sportTypes.length || Object.keys(filter.age).length || !noExperience;
  return (
    <>
      <PageHeader title="Тренеры" action={<SettingsButton />} />
      <Page>
        {canManage && <CoachReview onChange={loadCoaches} />}
        <FilterPanel
          openRef={openFilters}
          filters={filterConfig}
          onFilterChange={handleFilterChange}
          onReset={handleResetFilters}
          searchPlaceholder="Поиск тренеров"
          quickFilters={quickFilters}
          search={searchText}
          onSearch={(e) => setSearchText(e.target.value)}
        />

        {invalid && <ErrorBanner>Проверьте диапазоны возраста и опыта в фильтрах.</ErrorBanner>}
        {!invalid &&
          !loading &&
          !error &&
          mine &&
          (mine.pending && !mine.coachId && !canManage ? (
            <p role="status" className="pending-label">
              Анкета на рассмотрении
            </p>
          ) : (
            coaches.length > 0 && (
              <Advice
                ids={offer ? ['filters', 'createcoaches'] : 'filters'}
                actions={{ filters: () => openFilters.current(), createcoaches: create }}
              />
            )
          ))}

        {invalid ? null : loading ? (
          <SkeletonList />
        ) : !error && coaches.length === 0 ? (
          <Advice
            ids={filtered ? 'reset' : mine && offer ? 'createcoaches' : null}
            repeat={Boolean(filtered)}
            actions={{ reset: () => openFilters.current(), createcoaches: create }}
            fallback={
              <EmptyState
                icon="graduation-cap"
                title="Тренеров не найдено"
                message="По выбранным фильтрам никого нет."
                action={
                  <Button variant="ghost" onClick={handleResetFilters}>
                    Сбросить фильтры
                  </Button>
                }
              />
            }
          />
        ) : (
          <div className="catalog-grid">
            {coaches.map((coach) => (
              <CoachMiniCard key={coach.id} mine={mine} coach={coach} canManage={canManage} onDeleted={loadCoaches} />
            ))}
          </div>
        )}
        <CatalogMore feed={feed} />
      </Page>
      {(canManage || (mine && offer)) && <Fab label="Создать анкету тренера" onClick={create} />}
    </>
  );
};

export default Coaches;
