import { useNavigate } from 'react-router-dom';
import { useEffect, useState, useCallback, useMemo, useRef } from 'react';
import { useUserLocation } from '../context/useUserLocation.js';
import { nearbyPlaces } from '../utils/placeMap.js';
import { apiService } from '../services/api.js';
import { CatalogActions, useCatalogPermissions } from '../components/CatalogAdmin.jsx';
import PlaceCard from '../components/PlaceCard.jsx';
import { usePlaceMap } from '../ui/usePlaceMap.js';
import FilterPanel from '../components/FilterPanel.jsx';
import { DISTRICTS, SUBDISTRICTS, PLACE_TYPES, OUTDOOR_OPTIONS } from '../constants/filters.js';
import {
  Page,
  PageHeader,
  Fab,
  IconButton,
  Button,
  EmptyState,
  ErrorBanner,
  SkeletonList,
  MapView,
} from '../ui';

const PAGE_SIZE = 20;

const Places = () => {
  const navigate = useNavigate();
  const { location, pending, locate } = useUserLocation();
  const [radius, setRadius] = useState(null);
  const [locationError, setLocationError] = useState('');
  const nearby = radius !== null && Boolean(location);
  useEffect(() => {
    if (!location) setRadius(null);
  }, [location]);
  const canManage = useCatalogPermissions('places');
  const [pagePlaces, setPlaces] = useState([]);
  const [pageLoading, setLoading] = useState(true);
  const [pageError, setError] = useState(null);
  const { map, openMap } = usePlaceMap();
  const catalogMapOpen = Boolean(map && !map.place);
  const [page, setPage] = useState(0);
  const [pageCount, setTotalPages] = useState(0);
  const [mapPlaces, setMapPlaces] = useState([]);
  const [mapLoading, setMapLoading] = useState(false);
  const [mapError, setMapError] = useState(null);
  const [mapAttempt, setMapAttempt] = useState(0);
  const [filter, setFilter] = useState({
    district: null,
    subDistrict: null,
    outdoor: null,
    placeType: null,
  });
  const [searchText, setSearchText] = useState('');

  const needsAllPlaces = catalogMapOpen || nearby;
  const sorted = useMemo(() => nearby ? nearbyPlaces(mapPlaces, location.position, radius) : [],
    [nearby, mapPlaces, location, radius]);
  const totalPages = nearby ? Math.ceil(sorted.length / PAGE_SIZE) : pageCount;
  const currentPage = nearby ? Math.min(page, Math.max(0, totalPages - 1)) : page;
  const places = nearby ? sorted.slice(currentPage * PAGE_SIZE, (currentPage + 1) * PAGE_SIZE) : pagePlaces;
  const loading = nearby ? mapLoading : pageLoading;
  const error = nearby ? mapError : pageError;

  const latestRequest = useRef(0);

  const getFilterParams = useCallback(() => {
    const params = {};
    if (searchText) params.search = searchText;
    for (const [key, value] of Object.entries(filter)) {
      if (value) params[key] = value;
    }
    return params;
  }, [filter, searchText]);

  const loadPlaces = useCallback(async () => {
    const requestId = ++latestRequest.current;
    setLoading(true);
    setError(null);
    try {
      const response = await apiService.getPlaces({ ...getFilterParams(), page, size: PAGE_SIZE });
      if (requestId !== latestRequest.current) return;
      const pages = response?.totalPages ?? 0;
      if (page > 0 && page >= pages) {
        setPage(Math.max(0, pages - 1));
        return;
      }
      const items = response?.list || [];
      setPlaces(items);
      setTotalPages(pages);
    } catch (error) {
      if (requestId !== latestRequest.current) return;
      console.error('Failed to load places:', error);
      setError(error.message || 'Не удалось загрузить места');
    } finally {
      if (requestId === latestRequest.current) setLoading(false);
    }
  }, [getFilterParams, page]);

  useEffect(() => {
    if (!nearby) loadPlaces();
    return () => { latestRequest.current += 1; };
  }, [loadPlaces, nearby]);

  useEffect(() => {
    if (!needsAllPlaces) return;
    let active = true;
    setMapLoading(true);
    setMapError(null);
    setMapPlaces([]);
    // The map and distance sort use the same filtered list without fetching photos.
    apiService.getPlaces(getFilterParams())
      .then(response => { if (active) setMapPlaces(response?.list || []); })
      .catch(error => { if (active) setMapError(error.message || 'Не удалось загрузить карту'); })
      .finally(() => { if (active) setMapLoading(false); });
    return () => { active = false; };
  }, [needsAllPlaces, getFilterParams, mapAttempt]);

  const reload = () => nearby ? setMapAttempt(value => value + 1) : loadPlaces();

  const handleFilterChange = (key, value) => {
    setPage(0);
    setFilter((prev) => ({ ...prev, [key]: value }));
  };

  const toggleNearby = async () => {
    if (pending) return;
    setLocationError('');
    if (nearby) {
      setRadius(null);
      setPage(0);
      return;
    }
    try {
      await locate();
      setPage(0);
      setRadius(3000);
    } catch (reason) {
      setLocationError(reason.message);
    }
  };

  const handleResetFilters = () => {
    setLocationError('');
    setRadius(null);
    setPage(0);
    setFilter({ district: null, subDistrict: null, outdoor: null, placeType: null });
  };

  const setQuick = (placeType = null, outdoor = null) => {
    if (!placeType && !outdoor) setRadius(null);
    setLocationError('');
    setPage(0);
    setFilter(prev => ({ ...prev, placeType, outdoor }));
  };
  const quickFilters = [
    { label: 'Все', active: !nearby && !filter.placeType && !filter.outdoor, onClick: () => setQuick() },
    { label: 'Рядом со мной', active: nearby, onClick: toggleNearby },
    { label: 'Залы', active: filter.placeType === 'GYM' && !filter.outdoor, onClick: () => setQuick('GYM') },
    { label: 'На улице', active: !filter.placeType && filter.outdoor === 'true', onClick: () => setQuick(null, 'true') },
  ];

  const filterConfig = [
    { type: 'chip', key: 'placeType', title: 'Тип места', options: PLACE_TYPES, value: filter.placeType },
    { type: 'chip', key: 'district', title: 'Район', options: DISTRICTS, value: filter.district },
    { type: 'chip', key: 'subDistrict', title: 'Подрайон', options: SUBDISTRICTS, value: filter.subDistrict },
    { type: 'chip', key: 'outdoor', title: 'Расположение', options: OUTDOOR_OPTIONS, value: filter.outdoor },
  ];

  return (
    <>
      <PageHeader
        title="Места"
        action={<IconButton className="glass-icon" icon="map" label="Карта" onClick={() => openMap()} data-tour="places-map-btn" />}
      />
      <Page>
        {canManage && <Button to="/places/new" fullWidth className="catalog-create">Добавить место</Button>}
        <FilterPanel
          filters={filterConfig}
          onFilterChange={handleFilterChange}
          onReset={handleResetFilters}
          searchPlaceholder="Поиск мест"
          quickFilters={quickFilters}
          search={searchText}
          onSearch={(e) => { setPage(0); setSearchText(e.target.value); }}
        />

        {pending && !map && <p role="status">Определяем местоположение…</p>}
        {locationError && !pending && !location && <ErrorBanner>{locationError}</ErrorBanner>}
        {nearby && (
          <label className="nearby-radius">
            Сначала ближайшие
            <select aria-label="Радиус поиска" value={radius} onChange={event => {
              setRadius(Number(event.target.value));
              setPage(0);
            }}>
              {[1, 3, 5, 10].map(km => <option value={km * 1000} key={km}>До {km} км</option>)}
              <option value="Infinity">Любое расстояние</option>
            </select>
          </label>
        )}

        {error && <><ErrorBanner>{error}</ErrorBanner><Button variant="ghost" onClick={reload}>Повторить</Button></>}

        {loading ? (
          <SkeletonList />
        ) : !error && places.length === 0 ? (
          <EmptyState
            icon="map-pin"
            accent
            title="Мест не найдено"
            message={nearby ? "Увеличьте радиус или измените фильтры." : "По выбранным фильтрам ничего нет."}
            data-tour="places-empty"
            action={
              <Button variant="ghost" onClick={handleResetFilters} data-tour="places-reset-filters">
                Сбросить фильтры
              </Button>
            }
          />
        ) : !error && (
          <div className="catalog-grid" data-tour="places-list">
            {places.map((place, index) => (
              <PlaceCard place={place} onShowMap={() => openMap({ place })} key={place.id || index} first={index === 0} data-tour="place-card">
                {canManage && <CatalogActions catalog="places" item={place} onDeleted={reload} />}
              </PlaceCard>
            ))}
          </div>
        )}
        {totalPages > 1 && (
          <nav className="catalog-pagination" aria-label="Страницы мест">
            <Button variant="tint" size="sm" disabled={loading || currentPage === 0}
              onClick={() => { setPage(currentPage - 1); window.scrollTo(0, 0); }}>Назад</Button>
            <span aria-live="polite">Страница {currentPage + 1} из {totalPages}</span>
            <Button variant="tint" size="sm" disabled={loading || currentPage + 1 >= totalPages}
              onClick={() => { setPage(currentPage + 1); window.scrollTo(0, 0); }}>Далее</Button>
          </nav>
        )}
      </Page>
      {!map && <Fab label="Предложить место" onClick={() => navigate('/places/submit')} />}
      {map?.place && <MapView places={[map.place]} />}
      {catalogMapOpen && <MapView places={nearby ? sorted : mapPlaces} focusNearby={nearby}
        loading={mapLoading} error={mapError} onRetry={() => setMapAttempt(value => value + 1)} />}
    </>
  );
};

export default Places;
