// PlaceResponse.coordinates is a Google Maps URL with q=latitude,longitude.
export const placeMap = (coordinates) => {
  const match = typeof coordinates === 'string' && coordinates.match(/[?&]q=(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)(?:[&#]|$)/);
  if (!match) return null;
  const [, lat, lng] = match;
  if (Math.abs(lat) > 90 || Math.abs(lng) > 180) return null;
  return {
    position: [Number(lat), Number(lng)],
    google: `https://maps.google.com/?q=${lat},${lng}`,
    twoGis: `https://2gis.ru/geo/${lng},${lat}`,
    yandex: `https://yandex.ru/maps/?ll=${lng},${lat}&pt=${lng},${lat}&z=17`,
  };
};
