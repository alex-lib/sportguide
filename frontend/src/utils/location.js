const denied = 'Нет доступа к геопозиции. Проверьте разрешения в Telegram и на устройстве.';
const unavailable = 'Геопозиция недоступна. Проверьте настройки устройства или откройте приложение в Telegram на телефоне.';
const timedOut = 'Не удалось определить геопозицию. Попробуйте ещё раз.';

function normalize(coords) {
  const { latitude, longitude, horizontal_accuracy, accuracy } = coords || {};
  if (!Number.isFinite(latitude) || !Number.isFinite(longitude) || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
    throw new Error(unavailable);
  }
  const radius = horizontal_accuracy ?? accuracy;
  return { position: [latitude, longitude], accuracy: Number.isFinite(radius) && radius > 0 ? radius : null };
}

function browserLocation() {
  const policy = document.permissionsPolicy ?? document.featurePolicy;
  if (!window.isSecureContext || !navigator.geolocation || policy?.allowsFeature?.('geolocation') === false) {
    throw new Error(unavailable);
  }
  return new Promise((resolve, reject) => {
    try {
      navigator.geolocation.getCurrentPosition(
        result => resolve(result.coords),
        error => reject(new Error(error.code === 1 ? denied : timedOut)),
        { enableHighAccuracy: true, timeout: 12000, maximumAge: 0 }
      );
    } catch {
      reject(new Error(unavailable));
    }
  });
}

function waitForCallback(register, ms, fallback) {
  return new Promise((resolve, reject) => {
    const timeout = setTimeout(() => fallback === undefined ? reject(new Error(timedOut)) : resolve(fallback), ms);
    try {
      register(value => { clearTimeout(timeout); resolve(value); });
    } catch {
      clearTimeout(timeout);
      reject(new Error(unavailable));
    }
  });
}

// Never prompt a second time through the browser after the user declines in Telegram.
export async function requestPosition(webApp) {
  const manager = webApp?.LocationManager;
  const web = ['web', 'weba', 'webk'].includes(webApp?.platform);
  if (manager && webApp.isVersionAtLeast('8.0')) {
    if (!manager.isInited) {
      await waitForCallback(done => manager.init(() => done(true)), 3000, false);
    }
    if (manager.isInited && manager.isLocationAvailable) {
      const coords = await waitForCallback(done => manager.getLocation(done), 20000);
      if (!coords) throw new Error(denied);
      return normalize(coords);
    }
    if (!web) throw new Error(unavailable);
  }
  return normalize(await browserLocation());
}

const radians = degrees => degrees * Math.PI / 180;

// Great-circle distance in metres, not a walking or driving route.
export function distanceBetween([lat1, lon1], [lat2, lon2]) {
  const a = Math.sin(radians(lat2 - lat1) / 2) ** 2
    + Math.cos(radians(lat1)) * Math.cos(radians(lat2)) * Math.sin(radians(lon2 - lon1) / 2) ** 2;
  return 12742000 * Math.asin(Math.sqrt(Math.min(1, a)));
}

export function formatDistance(metres) {
  if (metres < 10) return '< 10 м';
  if (metres < 995) return `${Math.round(metres / 10) * 10} м`;
  return `${(metres / 1000).toLocaleString('ru-RU', { maximumFractionDigits: 1 })} км`;
}
