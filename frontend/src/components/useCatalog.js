import { useLocation } from 'react-router-dom';
import { useCallback, useEffect, useRef, useState } from 'react';
import { apiService } from '../services/api';

const empty = { list: [], loading: true, error: false, more: false, page: 0 };

export function useCatalog(method, params, enabled = true, size = 20) {
  const query = JSON.stringify(params);
  const [state, set] = useState(empty);
  const [revision, refresh] = useState(0);
  const generation = useRef(0);
  const busy = useRef(false);
  const reload = useCallback(() => refresh((n) => n + 1), []);
  const load = useCallback(
    async (page, token) => {
      if (busy.current || token !== generation.current) return;
      busy.current = true;
      set((old) => ({ ...old, loading: true, error: false }));
      try {
        const result = await apiService[method]({ ...JSON.parse(query), page, size });
        if (generation.current !== token) return;
        const batch = result.list || [];
        set((old) => {
          const ids = new Set(old.list.map((x) => x.id));
          const list = [...old.list, ...batch.filter((x) => x.id == null || !ids.has(x.id))];
          return {
            list,
            page: page + 1,
            more: list.length > old.list.length && page + 1 < result.totalPages,
            loading: false,
            error: false,
          };
        });
      } catch {
        if (generation.current === token) set((old) => ({ ...old, loading: false, error: true }));
      } finally {
        if (generation.current === token) busy.current = false;
      }
    },
    [method, query, size]
  );

  useEffect(() => {
    const token = ++generation.current;
    set(empty);
    busy.current = false;
    const timer = enabled && setTimeout(() => load(0, token), params.search ? 220 : 0);
    return () => {
      clearTimeout(timer);
      generation.current = token + 1;
    };
  }, [load, enabled, revision, params.search]);
  const next = useCallback(() => load(state.page, generation.current), [load, state.page]);
  return { ...state, initial: state.loading && !state.list.length, next, reload };
}

export function useMyCoach() {
  const [mine, set] = useState(null);
  useEffect(() => {
    let active = true;
    apiService
      .getMyCoach()
      .then((value) => {
        if (active) set(value);
      })
      .catch(() => {
        if (active) set({});
      });
    return () => {
      active = false;
    };
  }, []);
  return mine;
}

export function useFocusItem(kind, items) {
  const { state, key } = useLocation();
  const focused = useRef(null);
  useEffect(() => {
    if (!state?.focusId || !items.length || focused.current === key) return;
    const element = document.getElementById(kind + '-' + state.focusId);
    if (element) {
      element.scrollIntoView({ block: 'center' });
      focused.current = key;
    }
  }, [items, state, key, kind]);
}
