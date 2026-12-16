import { useEffect, useState } from 'react';
import { useLocation } from 'react-router-dom';
import Joyride, { EVENTS, STATUS } from 'react-joyride';
import { apiService } from '../services/api.js';
import TourTooltip from '../ui/TourTooltip.jsx';

export const TourContext = () => null;

export const TourProvider = ({ children }) => children;

export const TourPage = () => {
  const { pathname } = useLocation();
  const route = pathname.slice(1);
  // Only top-level pages have tours. Remount to avoid carrying steps between tabs.
  return route.includes('/') ? null : <RouteTour key={route} route={route} />;
};

const RouteTour = ({ route }) => {
  const [steps, setSteps] = useState([]);

  useEffect(() => {
    let cancelled = false;
    const load = async () => {
      if (await apiService.isTourShown(route) || cancelled) return;
      const data = await apiService.getTourSteps(route);
      if (cancelled) return;
      setSteps(data.map(step => {
        const isCreateButton = step.target === '[data-tour="fab-create"]';
        return {
          target: step.target,
          content: step.content,
          placement: step.placement || 'bottom',
          primary: step.isPrimary || false,
          disableBeacon: isCreateButton,
          disableScrolling: isCreateButton,
          isFixed: isCreateButton,
        };
      }));
    };
    load().catch(error => console.error('Tour load failed', error));
    return () => { cancelled = true; };
  }, [route]);

  const onTourEvent = ({ type, status }) => {
    if (type !== EVENTS.TOUR_END || ![STATUS.FINISHED, STATUS.SKIPPED].includes(status)) return;
    setSteps([]);
    apiService.syncTourShown(route).catch(error => console.error('Tour sync failed', error));
  };

  if (!steps.length) return null;
  return (
    <Joyride
      steps={steps}
      callback={onTourEvent}
      continuous
      showSkipButton
      spotlightClicks={false}
      tooltipComponent={TourTooltip}
      floaterProps={{ styles: { floater: { filter: 'none' } } }}
      styles={{
        overlay: { backgroundColor: 'transparent' },
        spotlight: { backgroundColor: 'transparent' },
        spotlightPadding: 0,
      }}
    />
  );
};
