import { useRef, useState } from 'react';
import { rangeError, rangeLabel } from '../utils/filterRanges.js';
import {
  SearchField,
  ChipRail,
  FilterChip,
  Sheet,
  SheetSection,
  Button,
  Range,
  Input,
  sportIconName,
  Icon,
} from '../ui';

/*
 * Shared, config-driven filter UI.
 *
 * Search expands in place of the quick-chip rail; collapsing preserves the query.
 * The rail surfaces the first chip/multiselect filter, plus a "Фильтры" control that
 * opens a bottom sheet with every filter. Selecting a chip applies immediately
 * (pages reload on change); the sheet's "Применить" just closes it.
 *
 * Config item: { type: 'chip'|'multiselect'|'number'|'range', key, title, options?, value, min?, max?, label? }
 */

const isSportKey = (key = '') => key.toLowerCase().includes('sport');

const filterActive = (f) => {
  if (!f || !f.type) return false;
  if (f.type === 'range') return f.value?.from != null || f.value?.to != null;
  if (f.type === 'multiselect') return Array.isArray(f.value) && f.value.length > 0;
  return f.value !== null && f.value !== undefined && f.value !== '';
};

const FilterPanel = ({ filters, onFilterChange, onReset, searchPlaceholder = 'Поиск', hideQuickChips = false, quickFilters, search = '', onSearch }) => {
  const [sheetOpen, setSheetOpen] = useState(false);
  const [searchOpen, setSearchOpen] = useState(false);
  const searchToggle = useRef(null);
  const searchInput = useRef(null);
  const collapseSearch = () => {
    setSearchOpen(false);
    requestAnimationFrame(() => searchToggle.current?.focus());
  };
  const clearSearch = () => {
    onSearch?.({ target: { value: '' } });
    searchInput.current?.focus();
  };

  if (!filters || !Array.isArray(filters) || filters.length === 0) return null;
  if (typeof onFilterChange !== 'function' || typeof onReset !== 'function') return null;

  const canSearch = typeof onSearch === 'function';
  const quick = filters.find((f) => f && (f.type === 'chip' || f.type === 'multiselect'));
  const activeCount = filters.filter(filterActive).length;

  const isSelected = (f, optValue) =>
    f.type === 'multiselect'
      ? Array.isArray(f.value) && f.value.includes(optValue)
      : f.value === optValue;

  const toggle = (f, optValue) => {
    if (f.type === 'multiselect') {
      const cur = Array.isArray(f.value) ? f.value : [];
      onFilterChange(f.key, cur.includes(optValue) ? cur.filter((v) => v !== optValue) : [...cur, optValue]);
    } else {
      onFilterChange(f.key, f.value === optValue ? null : optValue);
    }
  };

  const clear = (f) => onFilterChange(f.key, f.type === 'multiselect' ? [] : f.type === 'range' ? {} : null);
  const hasRangeError = filters.some(f => f.type === 'range' && rangeError(f.value, f.min, f.max));

  const optionIcon = (f, opt) => (isSportKey(f.key) ? sportIconName(opt.value) : opt.icon);

  const renderSheetFilter = (f) => {
    if (f.type === 'range') {
      const error = rangeError(f.value, f.min, f.max);
      return <SheetSection key={f.key} title={f.title}>
        <div className="filter-range">
          {['from', 'to'].map(bound => <label key={bound}>
            {bound === 'from' ? 'От' : 'До'}
            <Input type="number" inputMode="numeric" min={f.min} max={f.max} step="1"
              aria-label={`${f.title}: ${bound === 'from' ? 'от' : 'до'}`}
              aria-invalid={!!error} aria-describedby={error ? `${f.key}-error` : undefined}
              placeholder={String(bound === 'from' ? f.min : f.max)} value={f.value?.[bound] ?? ''}
              onChange={e => onFilterChange(f.key, { ...f.value, [bound]: e.target.value === '' ? null : Number(e.target.value) })} />
          </label>)}
        </div>
        {error && <p id={`${f.key}-error`} className="filter-range-error" role="alert">{error}</p>}
      </SheetSection>;
    }
    if (f.type === 'number') {
      return (
        <SheetSection key={f.key} title={f.title}>
          <Range
            min={f.min ?? 0}
            max={f.max ?? 100}
            value={f.value ?? ''}
            onChange={(e) => onFilterChange(f.key, e.target.value ? parseInt(e.target.value, 10) : null)}
          />
        </SheetSection>
      );
    }
    if (!Array.isArray(f.options)) return null;
    return (
      <SheetSection key={f.key} title={f.title}>
        <div className="sheet-chips">
          <FilterChip active={!filterActive(f)} onClick={() => clear(f)}>
            Все
          </FilterChip>
          {f.options.map((opt) =>
            opt && opt.value ? (
              <FilterChip
                key={opt.value}
                active={isSelected(f, opt.value)}
                icon={optionIcon(f, opt)}
                onClick={() => toggle(f, opt.value)}
              >
                {opt.label || opt.value}
              </FilterChip>
            ) : null
          )}
        </div>
      </SheetSection>
    );
  };

  const quickRail = quickFilters ? (
    <ChipRail>
      {quickFilters.map(option => (
        <FilterChip key={option.label} active={option.active} icon={option.icon} onClick={option.onClick}>
          {option.label}
        </FilterChip>
      ))}
    </ChipRail>
  ) : !hideQuickChips && (
    <ChipRail>
      {quick && (
        <FilterChip active={!filterActive(quick)} onClick={() => clear(quick)}>
          Все
        </FilterChip>
      )}
      {quick?.options?.map(opt => opt?.value ? (
        <FilterChip key={opt.value} active={isSelected(quick, opt.value)}
          icon={optionIcon(quick, opt)} onClick={() => toggle(quick, opt.value)}>
          {opt.label || opt.value}
        </FilterChip>
      ) : null)}
    </ChipRail>
  );

  return (
    <>
      <div className="filter-toolbar" data-tour={hideQuickChips ? 'chip-rail' : undefined}>
        {searchOpen ? (
          <div className="filter-search" data-tour="search-field-wrapper">
            <SearchField placeholder={searchPlaceholder} value={search} onChange={onSearch}
              inputRef={searchInput} autoFocus
              onKeyDown={event => {
                if (event.key === 'Escape') { event.preventDefault(); collapseSearch(); }
                if (event.key === 'Enter') { event.preventDefault(); event.currentTarget.blur(); }
              }} />
            {search && <button type="button" className="toolbar-icon" aria-label="Очистить поиск" onClick={clearSearch}>
              <Icon name="x" size={17} />
            </button>}
            <button type="button" className="toolbar-icon" aria-label="Свернуть поиск" onClick={collapseSearch}>
              <Icon name="arrow-left" size={18} />
            </button>
          </div>
        ) : <>
          {canSearch && <button type="button" ref={searchToggle} className="toolbar-icon" aria-label="Развернуть поиск"
            data-tour="search-field-wrapper" aria-expanded={false} onClick={() => setSearchOpen(true)}>
            <Icon name="search" size={18} />
          </button>}
          {quickRail}
        </>}
        <FilterChip className="filter-trigger" icon="sliders-horizontal" onClick={() => setSheetOpen(true)}
          aria-label={activeCount ? `Фильтры: ${activeCount}` : 'Фильтры'} title="Фильтры"
          aria-haspopup="dialog" aria-expanded={sheetOpen} aria-pressed={undefined}>
          {activeCount > 0 && <span className="filter-count" aria-hidden="true">{activeCount}</span>}
        </FilterChip>
      </div>
      {(activeCount > 0 || search) && <div className="active-filters" aria-label="Выбранные фильтры">
        {search && <FilterChip className="active-filter" aria-label={`Убрать поиск: ${search}`} onClick={clearSearch}>
          Поиск: {search}<Icon name="x" size={14} />
        </FilterChip>}
        {filters.filter(filterActive).flatMap(f => {
          if (f.type === 'range') {
            const label = `${f.title}: ${rangeLabel(f.value)}`;
            return <FilterChip key={f.key} className="active-filter" aria-label={`Убрать фильтр: ${label}`} onClick={() => clear(f)}>
              {label}<Icon name="x" size={14} />
            </FilterChip>;
          }
          const values = f.type === 'multiselect' ? f.value : [f.value];
          return values.map(value => {
            const label = `${f.title}: ${f.options?.find(option => option.value === value)?.label || value}`;
            return <FilterChip key={`${f.key}-${value}`} className="active-filter"
              aria-label={`Убрать фильтр: ${label}`}
              onClick={() => f.type === 'multiselect' ? toggle(f, value) : clear(f)}>
              {label}<Icon name="x" size={14} />
            </FilterChip>;
          });
        })}
      </div>}

      <Sheet
        open={sheetOpen}
        title="Фильтры"
        onClose={() => setSheetOpen(false)}
        footer={
          <>
            <Button variant="tint" fullWidth onClick={onReset}>
              Сбросить
            </Button>
            <Button fullWidth disabled={hasRangeError} onClick={() => setSheetOpen(false)}>
              Применить
            </Button>
          </>
        }
      >
        {filters.map(renderSheetFilter)}
      </Sheet>
    </>
  );
};

export default FilterPanel;
