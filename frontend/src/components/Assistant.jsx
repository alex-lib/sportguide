import { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import WebApp from '@twa-dev/sdk';
import { apiService } from '../services/api';
import { crop, stickers, tips, wideTitles } from './assistantTips';
import './Assistant.css';

const AssistantContext = createContext(null);

// Keep failed writes scoped to the current Telegram account until the next successful sync.
function pendingKey() {
  const id = WebApp.initDataUnsafe?.user?.id;
  return id ? 'sportguide:assistant:pending:' + id : null;
}

function pendingTips() {
  try {
    const key = pendingKey();
    const ids = key && JSON.parse(localStorage.getItem(key));
    return Array.isArray(ids) ? ids.filter((id) => Object.hasOwn(tips, id)) : [];
  } catch {
    return [];
  }
}

function persistPending(ids) {
  try {
    const key = pendingKey();
    if (!key) return;
    if (ids.length) localStorage.setItem(key, JSON.stringify(ids));
    else localStorage.removeItem(key);
  } catch {
    // Telegram Web may block storage. The server still tracks successful writes.
  }
}

function saveTip(id) {
  apiService
    .updateAssistant(id)
    .then(() => {
      persistPending(pendingTips().filter((item) => item !== id));
    })
    .catch(() => {
      // Retry pending tips on the next launch.
    });
}

export function AssistantProvider({ children }) {
  const [records, setRecords] = useState(null);
  useEffect(() => {
    let active = true;
    apiService
      .assistant()
      .then((list) => {
        if (!active || !Array.isArray(list)) return;
        const pending = pendingTips();
        setRecords([...list, ...pending]);
        pending.forEach(saveTip);
      })
      .catch(() => {
        // If the history is unavailable, use regular controls without replaying tips.
      });
    return () => {
      active = false;
    };
  }, []);

  const update = useCallback((id) => {
    setRecords((old) => [...old, id]);
    persistPending([...new Set([...pendingTips(), id])]);
    saveTip(id);
  }, []);
  return <AssistantContext.Provider value={{ records, update }}>{children}</AssistantContext.Provider>;
}

export function Advice({ ids, actions, fallback = null, className = '', onClose }) {
  const { records } = useContext(AssistantContext);
  if (!ids || records?.includes('disabled')) return fallback;
  if (!records) return fallback;
  const options = Array.isArray(ids) ? ids : [ids];
  return (
    <Tip
      key={options.join('-')}
      options={options}
      actions={actions}
      fallback={fallback}
      className={className}
      onClose={onClose}
    />
  );
}

function Tip({ options, actions, fallback, className, onClose }) {
  const { records, update } = useContext(AssistantContext);
  const [id] = useState(() => options.find((item) => !records.includes(item)));
  const [closed, setClosed] = useState(false);
  const node = useRef(null);
  const marked = useRef(false);
  const mark = useCallback(() => {
    if (!marked.current) {
      marked.current = true;
      update(id);
    }
  }, [id, update]);
  useEffect(() => {
    if (!node.current || !id || closed) return;
    if (!window.IntersectionObserver) {
      mark();
      return;
    }
    const observer = new IntersectionObserver(([entry]) => {
      if (entry.isIntersecting) {
        mark();
        observer.disconnect();
      }
    });
    observer.observe(node.current);
    return () => observer.disconnect();
  }, [id, closed, mark]);

  if (closed || !id) return fallback;
  const [pic, title, copy, button] = tips[id];
  const close = () => {
    mark();
    setClosed(true);
  };
  return (
    <aside
      ref={node}
      className={'sg-help ' + className}
      data-id={id}
      data-pose={crop[pic] ? 'portrait' : 'full'}
      style={{ '--crop': (crop[pic] || 0) + '%' }}
    >
      <button
        type="button"
        className="sg-hide"
        aria-label="Скрыть совет"
        onClick={() => {
          close();
          onClose?.();
        }}
      >
        ×
      </button>
      <strong className="sg-title">
        {wideTitles[id] ? (
          <>
            <span className="sg-wide">{wideTitles[id]}</span>
            <span className="sg-short">{title}</span>
          </>
        ) : (
          title
        )}
      </strong>
      <img className="sg-bot" alt="" src={stickers[pic]} />
      <div className="sg-words">
        <p>{copy}</p>
        <button
          type="button"
          className="sg-go"
          onClick={() => {
            close();
            actions?.[id]?.();
          }}
        >
          {button}
        </button>
      </div>
    </aside>
  );
}

export function RetryAdvice({ retry }) {
  const offline = !navigator.onLine;
  return (
    <Advice
      ids={offline ? 'offline' : 'retry'}
      actions={{ offline: retry, retry }}
      fallback={
        <button type="button" className="btn btn-tint" onClick={retry}>
          Не удалось загрузить. Повторить
        </button>
      }
    />
  );
}
