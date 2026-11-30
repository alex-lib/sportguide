export const rangeError = (value, min, max) => {
  const { from, to } = value || {};
  if ([from, to].some(n => n != null && (!Number.isInteger(n) || n < min || n > max))) {
    return `Укажите целое число от ${min} до ${max}`;
  }
  if (from != null && to != null && from > to) return 'Значение «от» не должно превышать «до»';
  return '';
};

export const rangeLabel = ({ from, to } = {}) =>
  [from != null ? `от ${from}` : '', to != null ? `до ${to}` : ''].filter(Boolean).join(' ');
