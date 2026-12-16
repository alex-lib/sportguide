/**
 * Omit the title to provide a scrolling header inside the modal body.
 */
const Modal = ({ open, title, cancelLabel = 'Отмена', hideCancel = false, onCancel, footer, bodyClassName = '', ambient = false, children }) => {
  if (!open) return null;
  return (
    <div className="modal" role="dialog" aria-modal="true">
      {ambient && <div className="app-atmosphere" aria-hidden="true" />}
      {title && <div className="modal-bar">
        {hideCancel ? <span className="spacer" /> : <button type="button" onClick={onCancel}>
          {cancelLabel}
        </button>}
        <span className="title">{title}</span>
        <span className="spacer" />
      </div>}
      <div className={`modal-body ${bodyClassName}`.trim()}>{children}</div>
      {footer && <div className="modal-footer">{footer}</div>}
    </div>
  );
};

export default Modal;
