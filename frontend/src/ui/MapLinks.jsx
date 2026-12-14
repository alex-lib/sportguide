import WebApp from '@twa-dev/sdk';
import Button from './Button.jsx';
import Icon from './Icon.jsx';
import Sheet from './Sheet.jsx';
import { placeMap } from '../utils/placeMap.js';

const MapLinks = ({ coordinates, onClose }) => {
  const point = placeMap(coordinates);
  if (!point) return null;

  const openLink = (event) => {
    if (WebApp.initData && WebApp.isVersionAtLeast('6.1')) {
      try {
        WebApp.openLink(event.currentTarget.href);
        event.preventDefault();
      } catch {
        // Keep the ordinary HTTPS link available if the Telegram bridge fails.
      }
    }
    onClose();
  };

  return (
    <Sheet open title="Выберите карту" onClose={onClose}
      footer={<Button variant="tint" fullWidth onClick={onClose}>Отмена</Button>}>
      <div className="map-options">
        {[
          ['Google Maps', point.google],
          ['Яндекс Карты', point.yandex],
          ['2ГИС', point.twoGis],
        ].map(([label, href]) => (
          <Button key={label} href={href} target="_blank" rel="noopener noreferrer" variant="ghost" onClick={openLink}>
            {label}<Icon name="chevron-right" size={18} />
          </Button>
        ))}
      </div>
    </Sheet>
  );
};

export default MapLinks;
