import { Advice } from '../components/Assistant';
import { SettingsButton } from '../ui/Page';
import CatalogMore from '../components/CatalogMore';
import { useCatalog, useFocusItem } from '../components/useCatalog';
import { useNavigate } from 'react-router-dom';
import { useEffect, useState, useRef } from 'react';
import { apiService } from '../services/api.js';
import FilterPanel from '../components/FilterPanel.jsx';
import EventCard from '../components/EventCard.jsx';
import './Events.css';
import { DISTRICTS } from '../constants/filters.js';
import { toLocalISODate } from '../utils/date.js';
import { Page, PageHeader, Fab, Button, EmptyState, SkeletonList } from '../ui';

const Events = () => {
  const navigate = useNavigate();
  const [canEdit, setCanEdit] = useState(false);
  const [filter, setFilter] = useState({
    district: null,
    date: null,
  });
  const [searchText, setSearchText] = useState('');

  const openFilters = useRef(null);

  useEffect(() => {
    let active = true;
    apiService
      .getEventPermissions()
      .then((permissions) => {
        if (active) setCanEdit(permissions.canEdit === true);
      })
      .catch(() => {
        if (active) setCanEdit(false);
      });
    return () => {
      active = false;
    };
  }, []);

  const filterParams = {};
  if (searchText) filterParams.search = searchText;
  if (filter.district) filterParams.district = filter.district;
  if (filter.date) filterParams.date = filter.date;

  const feed = useCatalog('getEvents', filterParams);
  const { list: events, initial: loading, error, reload: loadEvents } = feed;
  useFocusItem('event', events);

  const handleFilterChange = (key, value) => {
    setFilter((prev) => ({ ...prev, [key]: value }));
  };

  const handleResetFilters = () => {
    setSearchText('');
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
      <PageHeader title="События" action={<SettingsButton />} />
      <Page>
        <FilterPanel
          openRef={openFilters}
          filters={filterConfig}
          onFilterChange={handleFilterChange}
          onReset={handleResetFilters}
          searchPlaceholder="Поиск событий"
          search={searchText}
          onSearch={(e) => setSearchText(e.target.value)}
        />

        {!loading && !error && events.length > 0 && (
          <Advice
            ids={canEdit ? 'prefs' : ['prefs', 'createevents']}
            actions={{
              prefs: () => navigate('/settings'),
              createevents: () => navigate('/events/submit'),
            }}
          />
        )}

        {loading ? (
          <SkeletonList />
        ) : !error && events.length === 0 ? (
          <Advice
            ids={
              filter.date === dateOptions[0].value
                ? 'tomorrow'
                : searchText || filter.district || filter.date
                  ? 'reset'
                  : null
            }
            repeat
            actions={{
              tomorrow: () => handleFilterChange('date', dateOptions[1].value),
              reset: () => openFilters.current(),
            }}
            fallback={
              <EmptyState
                icon="calendar"
                title="Пока ничего нет"
                message="По выбранным фильтрам событий не нашлось."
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
            {events.map((event, index) => (
              <EventCard key={event.id || index} event={event} canEdit={canEdit} onDeleted={loadEvents} />
            ))}
          </div>
        )}
        <CatalogMore feed={feed} />
      </Page>
      <Fab label="Предложить событие" onClick={() => navigate('/events/submit')} />
    </>
  );
};

export default Events;
