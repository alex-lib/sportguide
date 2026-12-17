import { Advice, RetryAdvice } from '../components/Assistant';
import { SettingsButton } from '../ui/Page';
import MapSwitch from '../ui/MapSwitch';
import CatalogMore from '../components/CatalogMore';
import { useCatalog, useFocusItem } from '../components/useCatalog';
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
import { Page, PageHeader, Fab, Button, EmptyState, ErrorBanner, SkeletonList, MapView } from '../ui';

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
  const openFilters = useRef(null);
  const { map, openMap } = usePlaceMap();
  const catalogMapOpen = Boolean(map && !map.place);
  const [limit, setLimit] = useState(PAGE_SIZE);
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
  const sorted = useMemo(
    () => (nearby ? nearbyPlaces(mapPlaces, location.position, radius) : []),
    [nearby, mapPlaces, location, radius]
  );
  const getFilterParams = useCallback(() => {
    const params = {};
    if (searchText) params.search = searchText;
    for (const [key, value] of Object.entries(filter)) {
      if (value) params[key] = value;
    }
    return params;
  }, [filter, searchText]);

  const feed = useCatalog('getPlaces', getFilterParams(), !nearby);
  const places = nearby ? sorted.slice(0, limit) : feed.list;
  const loading = nearby ? mapLoading : feed.initial;
  const error = nearby ? mapError : feed.error;
  useFocusItem('place', places);
  const nextNearby = useCallback(() => setLimit((n) => n + PAGE_SIZE), []);
  const nearbyFeed = { list: places, loading, more: sorted.length > limit, next: nextNearby };
  useEffect(() => {
    if (!needsAllPlaces) return;
    let active = true;
    setMapLoading(true);
    setMapError(null);
    setMapPlaces([]);
    // The map and distance sort use the same filtered list without fetching photos.
    apiService
      .getPlaces(getFilterParams())
      .then((response) => {
        if (active) setMapPlaces(response?.list || []);
      })
      .catch((error) => {
        if (active) setMapError(error.message || 'Не удалось загрузить карту');
      })
      .finally(() => {
        if (active) setMapLoading(false);
      });
    return () => {
      active = false;
    };
  }, [needsAllPlaces, getFilterParams, mapAttempt]);

  const reload = () => (nearby ? setMapAttempt((value) => value + 1) : feed.reload());

  const handleFilterChange = (key, value) => {
    setLimit(PAGE_SIZE);
    setFilter((prev) => ({ ...prev, [key]: value }));
  };

  const toggleNearby = async () => {
    if (pending) return;
    setLocationError('');
    if (nearby) {
      setRadius(null);
      setLimit(PAGE_SIZE);
      return;
    }
    try {
      await locate();
      setLimit(PAGE_SIZE);
      setRadius(3000);
    } catch (reason) {
      setLocationError(reason.message);
    }
  };

  const handleResetFilters = () => {
    setSearchText('');
    setLocationError('');
    setRadius(null);
    setLimit(PAGE_SIZE);
    setFilter({ district: null, subDistrict: null, outdoor: null, placeType: null });
  };

  const setQuick = (placeType = null, outdoor = null) => {
    if (!placeType && !outdoor) setRadius(null);
    setLocationError('');
    setLimit(PAGE_SIZE);
    setFilter((prev) => ({ ...prev, placeType, outdoor }));
  };
  const quickFilters = [
    { label: 'Все', active: !nearby && !filter.placeType && !filter.outdoor, onClick: () => setQuick() },
    { label: 'Рядом со мной', active: nearby, onClick: toggleNearby },
    { label: 'Залы', active: filter.placeType === 'GYM' && !filter.outdoor, onClick: () => setQuick('GYM') },
    {
      label: 'На улице',
      active: !filter.placeType && filter.outdoor === 'true',
      onClick: () => setQuick(null, 'true'),
    },
  ];

  const filterConfig = [
    { type: 'chip', key: 'placeType', title: 'Тип места', options: PLACE_TYPES, value: filter.placeType },
    { type: 'chip', key: 'district', title: 'Район', options: DISTRICTS, value: filter.district },
    { type: 'chip', key: 'subDistrict', title: 'Подрайон', options: SUBDISTRICTS, value: filter.subDistrict },
    { type: 'chip', key: 'outdoor', title: 'Расположение', options: OUTDOOR_OPTIONS, value: filter.outdoor },
  ];

  const filtered = Boolean(searchText || Object.values(filter).some(Boolean));
  const openCatalogMap = () => openMap();
  const advice = locationError ? 'district' : !places.length ? null : filtered || nearby ? 'map' : 'near';

  return (
    <>
      <PageHeader title="Места" action={<SettingsButton />} />
      <Page>
        <FilterPanel
          openRef={openFilters}
          filters={filterConfig}
          onFilterChange={handleFilterChange}
          onReset={handleResetFilters}
          searchPlaceholder="Поиск мест"
          quickFilters={quickFilters}
          search={searchText}
          onSearch={(e) => {
            setLimit(PAGE_SIZE);
            setSearchText(e.target.value);
          }}
        />

        <MapSwitch toggle={openCatalogMap} disabled={loading || !places.length} />
        {!map && !loading && !error && !pending && (
          <Advice
            ids={advice}
            repeat={Boolean(locationError)}
            actions={{
              near: toggleNearby,
              map: openCatalogMap,
              district: () => {
                setLocationError('');
                openFilters.current();
              },
            }}
            fallback={locationError && <ErrorBanner>{locationError}</ErrorBanner>}
          />
        )}
        {pending && !map && <p role="status">Определяем местоположение…</p>}
        {nearby && (
          <label className="nearby-radius">
            Сначала ближайшие
            <select
              aria-label="Радиус поиска"
              value={radius}
              onChange={(event) => {
                setRadius(Number(event.target.value));
                setLimit(PAGE_SIZE);
              }}
            >
              {[1, 3, 5, 10].map((km) => (
                <option value={km * 1000} key={km}>
                  До {km} км
                </option>
              ))}
              <option value="Infinity">Любое расстояние</option>
            </select>
          </label>
        )}

        {nearby && error && <RetryAdvice retry={reload} />}
        {loading ? (
          <SkeletonList />
        ) : !error && places.length === 0 ? (
          <Advice
            ids={!pending && !locationError && !map ? 'createplaces' : null}
            repeat
            actions={{ createplaces: () => navigate('/places/submit') }}
            fallback={
              <EmptyState
                icon="map-pin"
                accent
                title="Мест не найдено"
                message={nearby ? 'Увеличьте радиус или измените фильтры.' : 'По выбранным фильтрам ничего нет.'}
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
            {places.map((place, index) => (
              <PlaceCard
                id={'place-' + place.id}
                place={place}
                onShowMap={() => openMap({ place })}
                key={place.id || index}
                first={index === 0}
                data-testid="place-card"
              >
                {canManage && <CatalogActions catalog="places" item={place} onDeleted={reload} />}
              </PlaceCard>
            ))}
          </div>
        )}
        {!map && <CatalogMore feed={nearby ? nearbyFeed : feed} />}
      </Page>
      {!map && <Fab label="Предложить место" onClick={() => navigate('/places/submit')} />}
      {map?.place && <MapView places={[map.place]} />}
      {catalogMapOpen && (
        <MapView
          places={nearby ? sorted : mapPlaces}
          focusNearby={nearby}
          loading={mapLoading}
          error={mapError}
          onRetry={() => setMapAttempt((value) => value + 1)}
        />
      )}
    </>
  );
};

export default Places;
