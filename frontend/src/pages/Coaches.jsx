import { useNavigate } from 'react-router-dom';
import { useEffect, useState, useCallback, useRef } from 'react';
import CoachMiniCard from '../components/CoachMiniCard.jsx';
import './Coaches.css';
import { apiService } from '../services/api.js';
import { useCatalogPermissions } from '../components/CatalogAdmin.jsx';
import FilterPanel from '../components/FilterPanel.jsx';
import { SPORT_TYPES, SEX_OPTIONS } from '../constants/filters.js';
import {
  Page,
  PageHeader,
  Fab,
  Button,
  EmptyState,
  ErrorBanner,
  SkeletonList,
} from '../ui';
import { rangeError } from '../utils/filterRanges.js';
import { pluralRu } from '../utils/plural.js';

const Coaches = () => {
  const navigate = useNavigate();
  const canManage = useCatalogPermissions('coaches');
  const [coaches, setCoaches] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [filter, setFilter] = useState({
    sportTypes: [],
    age: {},
    sex: null,
    yearsOfExperience: {},
  });
  const [searchText, setSearchText] = useState('');

  const latestRequest = useRef(0);

  const loadCoaches = useCallback(async () => {
    const requestId = ++latestRequest.current;
    if (rangeError(filter.age, 18, 100) || rangeError(filter.yearsOfExperience, 0, 80)) {
      setCoaches([]);
      setLoading(false);
      setError('Проверьте диапазоны возраста и опыта в фильтрах.');
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const filterParams = {};
      if (searchText) filterParams.search = searchText;
      if (filter.sportTypes && filter.sportTypes.length > 0) filterParams.sportTypes = filter.sportTypes;
      if (filter.age.from != null) filterParams.ageFrom = filter.age.from;
      if (filter.age.to != null) filterParams.ageTo = filter.age.to;
      if (filter.sex) filterParams.sex = filter.sex;
      if (filter.yearsOfExperience.from != null) filterParams.experienceFrom = filter.yearsOfExperience.from;
      if (filter.yearsOfExperience.to != null) filterParams.experienceTo = filter.yearsOfExperience.to;

      const response = await apiService.getCoaches(filterParams);
      if (requestId !== latestRequest.current) return;
      setCoaches(response?.list || []);
    } catch (error) {
      if (requestId !== latestRequest.current) return;
      console.error('Failed to load coaches:', error);
      setError(error.message || 'Не удалось загрузить тренеров');
    } finally {
      if (requestId === latestRequest.current) setLoading(false);
    }
  }, [filter, searchText]);

  useEffect(() => {
    loadCoaches();
  }, [loadCoaches]);

  const handleFilterChange = (key, value) => {
    setFilter((prev) => ({ ...prev, [key]: value }));
  };

  const handleResetFilters = () => {
    setFilter({ sportTypes: [], age: {}, sex: null, yearsOfExperience: {} });
  };

  const filterConfig = [
    { type: 'multiselect', key: 'sportTypes', title: 'Вид спорта', options: SPORT_TYPES, value: filter.sportTypes },
    { type: 'chip', key: 'sex', title: 'Пол', options: SEX_OPTIONS, value: filter.sex },
    { type: 'range', key: 'age', title: 'Возраст', value: filter.age, min: 18, max: 100 },
    { type: 'range', key: 'yearsOfExperience', title: 'Опыт работы', value: filter.yearsOfExperience, min: 0, max: 80 },
  ];

  const noExperience = filter.yearsOfExperience.from == null && filter.yearsOfExperience.to == null;
  const setQuick = (sportTypes = [], yearsOfExperience = {}) => setFilter(prev => ({ ...prev, sportTypes, yearsOfExperience }));
  const quickFilters = [
    { label: 'Все', active: !filter.sportTypes.length && noExperience, onClick: () => setQuick() },
    { label: 'Фитнес', active: filter.sportTypes.length === 1 && filter.sportTypes[0] === 'FITNESS' && noExperience,
      onClick: () => setQuick(['FITNESS']) },
    { label: 'Опыт от 5 лет', active: !filter.sportTypes.length && filter.yearsOfExperience.from === 5 && filter.yearsOfExperience.to == null,
      onClick: () => setQuick([], { from: 5 }) },
  ];

  const eyebrow =
    !loading && coaches.length > 0
      ? `${coaches.length} ${pluralRu(coaches.length, ['тренер', 'тренера', 'тренеров'])}`
      : undefined;

  return (
    <>
      <PageHeader
        eyebrow={eyebrow}
        title="Тренеры"
        // action={<IconButton icon="arrow-up-down" label="Сортировка" />}
      />
      <Page>
        {canManage && <Button to="/coaches/new" fullWidth className="catalog-create">Добавить тренера</Button>}
        <FilterPanel
          filters={filterConfig}
          onFilterChange={handleFilterChange}
          onReset={handleResetFilters}
          searchPlaceholder="Поиск тренеров"
          quickFilters={quickFilters}
          search={searchText}
          onSearch={(e) => setSearchText(e.target.value)}
        />

        {error && <ErrorBanner>{error}</ErrorBanner>}

        {loading ? (
          <SkeletonList />
        ) : !error && coaches.length === 0 ? (
          <EmptyState
            icon="graduation-cap"
            title="Тренеров не найдено"
            message="По выбранным фильтрам никого нет."
            data-tour="coaches-empty"
            action={
              <Button variant="ghost" onClick={handleResetFilters} data-tour="coaches-reset-filters">
                Сбросить фильтры
              </Button>
            }
          />
        ) : (
          <div className="catalog-grid" data-tour="coaches-list">
            {coaches.map((coach) => (
              <CoachMiniCard key={coach.id} coach={coach} canManage={canManage} onDeleted={loadCoaches} />
            ))}
          </div>
        )}
      </Page>
      <Fab label="Создать анкету тренера" onClick={() => navigate('/coaches/submit')} />
    </>
  );
};

export default Coaches;
