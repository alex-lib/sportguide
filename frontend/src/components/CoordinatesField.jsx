import { Field, Input } from '../ui';

function validateCoordinates({ currentTarget: input }) {
  const pair = input.value.trim().match(/^([+-]?\d+(?:\.\d+)?)\s*,\s*([+-]?\d+(?:\.\d+)?)$/);
  const valid = pair && Math.abs(pair[1]) <= 90 && Math.abs(pair[2]) <= 180;
  input.setCustomValidity(!input.value || valid ? '' : 'Укажите широту и долготу через запятую, например 51.65, 39.15.');
}

export default function CoordinatesField({ value, onChange }) {
  return <Field label="Координаты">
    <Input name="coordinates" aria-label="Координаты" required maxLength={100} placeholder="51.65, 39.15"
      value={value} onChange={onChange} onInput={validateCoordinates} />
  </Field>;
}
