import { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { apiService } from '../services/api';
import { crop, stickers, tips, wideTitles } from './assistantTips';
import './Assistant.css';

const AssistantContext = createContext(null);

export function AssistantProvider({ children }) {
  const [records, setRecords] = useState(null);
  const [failed, setFailed] = useState(false);
  const queue = useRef(Promise.resolve());
  useEffect(() => {
    let active = true;
    apiService
      .assistant()
      .then((list) => {
        if (active) setRecords(Array.isArray(list) ? list : []);
      })
      .catch(() => {
        if (active) {
          setFailed(true);
          setRecords([]);
        }
      });
    return () => {
      active = false;
    };
  }, []);

  const update = useCallback((action) => {
    setRecords((old) =>
      action === 'reset'
        ? []
        : action === 'enabled'
          ? old.filter((x) => x !== 'disabled')
          : [...new Set([...old, action])]
    );
    queue.current = queue.current.then(() => apiService.updateAssistant(action)).catch(() => setFailed(true));
  }, []);
  return <AssistantContext.Provider value={{ records, update, failed }}>{children}</AssistantContext.Provider>;
}

export function AssistantSettings() {
  const { records, update, failed } = useContext(AssistantContext);
  const navigate = useNavigate();
  const enabled = !records?.includes('disabled');
  return (
    <section className="sg-settings">
      <h2 className="settings-section-title">Помощник</h2>
      <div className="settings-card">
        <button
          role="switch"
          disabled={!records}
          aria-checked={enabled}
          onClick={() => update(enabled ? 'disabled' : 'enabled')}
        >
          Советы помощника
          <i />
        </button>
        <button
          className="sg-replay"
          disabled={!records}
          onClick={() => {
            update('reset');
            navigate('/');
          }}
        >
          Показать подсказки заново <span>↻</span>
        </button>
      </div>
      {failed && <p role="status">Не удалось синхронизировать подсказки. Настройка действует до перезагрузки.</p>}
    </section>
  );
}

// A page offers one tip per visit. Empty states and errors recur when the condition recurs.
export function Advice({ ids, actions, repeat = false, fallback = null, className = '', onClose }) {
  const { records } = useContext(AssistantContext);
  if (!ids || records?.includes('disabled')) return fallback;
  if (!records) return fallback;
  const options = Array.isArray(ids) ? ids : [ids];
  return (
    <Tip
      key={options.join('-')}
      options={options}
      actions={actions}
      repeat={repeat}
      fallback={fallback}
      className={className}
      onClose={onClose}
    />
  );
}

function Tip({ options, actions, repeat, fallback, className, onClose }) {
  const { records, update } = useContext(AssistantContext);
  const [id] = useState(() => options.find((item) => repeat || !records.includes(item)));
  const [closed, setClosed] = useState(false);
  const node = useRef(null);
  const marked = useRef(false);
  const mark = useCallback(() => {
    if (!repeat && !marked.current) {
      marked.current = true;
      update(id);
    }
  }, [repeat, id, update]);
  useEffect(() => {
    if (!node.current || repeat || !id || closed) return;
    if (!window.IntersectionObserver) {
      mark();
      return;
    }
    let timer;
    const observer = new IntersectionObserver(
      ([entry]) => {
        clearTimeout(timer);
        if (entry.intersectionRatio >= 0.6) timer = setTimeout(mark, 1500);
      },
      { threshold: 0.6 }
    );
    observer.observe(node.current);
    return () => {
      clearTimeout(timer);
      observer.disconnect();
    };
  }, [id, closed, repeat, mark]);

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
      repeat
      actions={{ offline: retry, retry }}
      fallback={
        <button type="button" className="btn btn-tint" onClick={retry}>
          Не удалось загрузить. Повторить
        </button>
      }
    />
  );
}
