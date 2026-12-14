import { useCallback, useRef, useState } from 'react';
import WebApp from '@twa-dev/sdk';
import { requestPosition } from '../utils/location.js';
import { LocationContext } from './useUserLocation.js';

// The last fix lives only in memory. It never enters API requests, storage or router state.
export function LocationProvider({ children }) {
  const [location, setLocation] = useState(null);
  const [pending, setPending] = useState(false);
  const inFlight = useRef(null);
  const locate = useCallback(() => {
    if (!inFlight.current) {
      setPending(true);
      inFlight.current = requestPosition(WebApp).then(fix => {
        setLocation(fix);
        return fix;
      }).catch(error => {
        setLocation(null);
        throw error;
      }).finally(() => {
        inFlight.current = null;
        setPending(false);
      });
    }
    return inFlight.current;
  }, []);
  return <LocationContext.Provider value={{ location, pending, locate }}>{children}</LocationContext.Provider>;
}
