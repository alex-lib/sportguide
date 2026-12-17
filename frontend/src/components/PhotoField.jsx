import { ImagePlus, Images, Trash2 } from 'lucide-react';
import { useRef } from 'react';
export default function PhotoField({ preview, preparing, choose, reset }) {
  const file = useRef(null);
  return (
    <div className="photo-field">
      <input
        ref={file}
        type="file"
        aria-label="Фото"
        accept="image/jpeg,image/png,image/webp"
        disabled={preparing}
        onChange={choose}
      />
      {preview ? (
        <div className="picked">
          <img src={preview} alt="Выбранное фото" />
          <div>
            <button type="button" disabled={preparing} onClick={() => file.current.click()}>
              <Images size={17} />
              Заменить
            </button>
            <button
              type="button"
              onClick={() => {
                file.current.value = '';
                reset();
              }}
              disabled={preparing}
              aria-label="Удалить фото"
            >
              <Trash2 size={18} />
            </button>
          </div>
        </div>
      ) : (
        <button
          className="choose"
          aria-label="Добавить фото"
          type="button"
          disabled={preparing}
          onClick={() => file.current.click()}
        >
          <span>
            <ImagePlus size={25} strokeWidth={1.8} />
          </span>
          <strong>{preparing ? 'Подготавливаем фото…' : 'Добавить фото'}</strong>
          <small>JPG, PNG или WebP</small>
        </button>
      )}
    </div>
  );
}
