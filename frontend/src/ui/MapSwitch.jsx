import { ListFilter, Map } from 'lucide-react';
export default function MapSwitch({ map = false, toggle, disabled }) {
  return (
    <span className="mapmode" role="group" aria-label="Отображение мест">
      <button type="button" aria-pressed={!map} onClick={map ? toggle : () => window.scrollTo(0, 0)}>
        <ListFilter size={17} />
        Список
      </button>
      <button
        type="button"
        aria-pressed={map}
        data-testid="places-map-btn"
        onClick={map ? undefined : toggle}
        disabled={disabled}
      >
        <Map size={17} />
        Карта
      </button>
    </span>
  );
}
