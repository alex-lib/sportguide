import { useEffect, useRef } from 'react';
import { Button } from '../ui';
import { RetryAdvice } from './Assistant';

export default function CatalogMore({ feed: { more, loading, next, error, list } }) {
  const ref = useRef(null);
  useEffect(() => {
    if (!ref.current || loading || error || !more || !window.IntersectionObserver) return;
    const observer = new IntersectionObserver(
      ([entry]) => {
        if (entry.isIntersecting) next();
      },
      { rootMargin: '0px 0px 240px' }
    );
    observer.observe(ref.current);
    return () => observer.disconnect();
  }, [more, loading, next, error]);
  if (error) return <RetryAdvice retry={next} />;
  if (!more || !list.length) return null;
  return (
    <div ref={ref} className="catalog-more" role="status">
      {loading ? 'Загрузка…' : !window.IntersectionObserver && <Button onClick={next}>Загрузить ещё</Button>}
    </div>
  );
}
