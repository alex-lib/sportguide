import { useEffect, useState } from 'react';
import { apiService } from '../services/api.js';
import { createPortal } from 'react-dom';
import { useNavigate } from 'react-router-dom';
import { Button, Icon, ErrorBanner, Modal, CardText } from '../ui';

export const useCatalogPermissions = (catalog) => {
  const [allowed, setAllowed] = useState(false);
  useEffect(() => {
    let active = true;
    apiService
      .getCatalogPermissions(catalog)
      .then((permissions) => {
        if (active) setAllowed(permissions.canManage === true);
      })
      .catch(() => {
        if (active) setAllowed(false);
      });
    return () => {
      active = false;
    };
  }, [catalog]);
  return allowed;
};

export const CatalogActions = ({ catalog, item, onDeleted }) => {
  const navigate = useNavigate();
  const [confirming, setConfirming] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [error, setError] = useState('');
  const remove = async () => {
    if (deleting) return;
    setDeleting(true);
    setError('');
    try {
      await apiService.deleteCatalogItem(catalog, item.id);
      setConfirming(false);
      onDeleted();
    } catch (failure) {
      if (failure.response?.status === 404) {
        setConfirming(false);
        onDeleted();
      } else
        setError(
          failure.response?.status === 403
            ? 'Недостаточно прав для удаления.'
            : 'Не удалось удалить. Попробуйте ещё раз.'
        );
    } finally {
      setDeleting(false);
    }
  };
  return (
    <>
      <Button
        size="sm"
        variant="tint"
        aria-label="Редактировать"
        title="Редактировать"
        onClick={() => navigate('/' + catalog + '/' + item.id + '/edit', { state: { returnTo: catalog } })}
      >
        <Icon name="pencil" size={15} />
      </Button>
      <Button
        size="sm"
        variant="danger"
        aria-label="Удалить"
        title="Удалить"
        onClick={() => {
          setError('');
          setConfirming(true);
        }}
      >
        <Icon name="trash-2" size={15} />
      </Button>
      {createPortal(
        <Modal
          open={confirming}
          title="Удаление"
          onCancel={() => {
            if (!deleting) setConfirming(false);
          }}
        >
          <CardText>Удалить «{item.name}»? Восстановить запись после удаления не получится.</CardText>
          {catalog === 'places' && <CardText>Место также исчезнет из списка мест работы тренеров.</CardText>}
          {error && (
            <div role="alert">
              <ErrorBanner>{error}</ErrorBanner>
            </div>
          )}
          <Button variant="danger" fullWidth disabled={deleting} onClick={remove}>
            {deleting ? 'Удаляем…' : 'Подтвердить удаление'}
          </Button>
          <Button variant="ghost" fullWidth disabled={deleting} onClick={() => setConfirming(false)}>
            Отмена
          </Button>
        </Modal>,
        document.body
      )}
    </>
  );
};
