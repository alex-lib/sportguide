import { useNavigate } from 'react-router-dom';
import { useEffect, useState, useCallback, useRef } from 'react';
import { apiService } from '../services/api.js';
import FilterPanel from '../components/FilterPanel.jsx';
import EventCard from '../components/EventCard.jsx';
import './Events.css';
import { DISTRICTS } from '../constants/filters.js';
import { toLocalISODate } from '../utils/date.js';
import {
  Page,
  PageHeader,
  Fab,
  Button,
  EmptyState,
  ErrorBanner,
  SkeletonList,
} from '../ui';

const Events = () => {
  const navigate = useNavigate();
  const [events, setEvents] = useState([]);
  const [canEdit, setCanEdit] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [filter, setFilter] = useState({
    district: null,
    date: null,
  });
  const [searchText, setSearchText] = useState('');

  const latestRequest = useRef(0);

  useEffect(() => {
    let active = true;
    apiService.getEventPermissions()
      .then((permissions) => { if (active) setCanEdit(permissions.canEdit === true); })
      .catch(() => { if (active) setCanEdit(false); });
    return () => { active = false; };
  }, []);

  const loadEvents = useCallback(async () => {
    const requestId = ++latestRequest.current;
    setLoading(true);
    setError(null);
    try {
      const filterParams = {};
      if (searchText) filterParams.search = searchText;
      if (filter.district) filterParams.district = filter.district;
      if (filter.date) filterParams.date = filter.date;

      const response = await apiService.getEvents(filterParams);
      if (requestId !== latestRequest.current) return;
      setEvents(response?.list || []);
    } catch (error) {
      if (requestId !== latestRequest.current) return;
      console.error('Failed to load events:', error);
      setError(error.message || 'Не удалось загрузить события');
    } finally {
      if (requestId === latestRequest.current) setLoading(false);
    }
  }, [filter, searchText]);

  useEffect(() => {
    loadEvents();
  }, [loadEvents]);

  const handleFilterChange = (key, value) => {
    setFilter((prev) => ({ ...prev, [key]: value }));
  };

  const handleResetFilters = () => {
    setFilter({ district: null, date: null });
  };

  const dateOptions = [
    { value: toLocalISODate(new Date()), label: 'Сегодня' },
    { value: toLocalISODate(new Date(Date.now() + 86400000)), label: 'Завтра' },
  ];

  const filterConfig = [
    { type: 'chip', key: 'date', title: 'Дата', options: dateOptions, value: filter.date },
    { type: 'chip', key: 'district', title: 'Район', options: DISTRICTS || [], value: filter.district },
  ];

  return (
    <>
      <PageHeader
        title="События"
        // action={<IconButton icon="arrow-up-down" label="Сортировка" />}
      />
      <Page>
        <FilterPanel
          filters={filterConfig}
          onFilterChange={handleFilterChange}
          onReset={handleResetFilters}
          searchPlaceholder="Поиск событий"
          search={searchText}
          onSearch={(e) => setSearchText(e.target.value)}
        />

        {error && <ErrorBanner>{error}</ErrorBanner>}

        {loading ? (
          <SkeletonList />
        ) : !error && events.length === 0 ? (
          <EmptyState
            icon="calendar"
            title="Пока ничего нет"
            message="По выбранным фильтрам событий не нашлось."
            data-tour="events-empty"
            action={
              <Button variant="ghost" onClick={handleResetFilters} data-tour="events-reset-filters">
                Сбросить фильтры
              </Button>
            }
          />
        ) : (
          <div className="catalog-grid" data-tour="events-list">
            {events.map((event, index) => (
              <EventCard key={event.id || index} event={event} canEdit={canEdit} />
            ))}
          </div>
        )}
      </Page>
      <Fab label="Предложить событие" onClick={() => navigate('/events/submit')} />
    </>
  );
};

export default Events;
