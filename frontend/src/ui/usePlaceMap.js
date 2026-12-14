import { useLocation, useNavigate } from 'react-router-dom';

// One history entry per layer so Telegram and browser Back both return to the same map.
export const usePlaceMap = () => {
  const location = useLocation();
  const navigate = useNavigate();
  const map = location.state?.placeMap;
  const openMap = (options = {}) => navigate(location, { state: { ...location.state, placeMap: options } });
  return {
    map,
    openMap,
    mapCoordinates: location.state?.mapCoordinates,
    chooseMap: (mapCoordinates) => navigate(location, { state: { ...location.state, mapCoordinates } }),
    openCard: (cardId) => openMap({ ...map, cardId }),
    back: () => navigate(-1),
  };
};
