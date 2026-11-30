/* Sports missing from Lucide, drawn on the same 24px outline grid. */
const paths = {
  'sport-basketball': ['M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0', 'M3 12h18M12 3v18M5.6 5.6c6 2 6.8 10.8 12.8 12.8M18.4 5.6c-6 2-6.8 10.8-12.8 12.8'],
  'sport-hockey': ['m6 3 7 14h6a2 2 0 0 1 0 4h-7L3 5M4 20h3'],
  'sport-boxing': ['M8 17v4h9v-5c3-2 4-5 3-8-1-3-3-4-6-4H9C6 4 5 7 6 10l-2 1v4l4 2ZM8 17h9M6 10l4 3v3'],
  'sport-padel': ['M8 15c-5-5-2-12 3-12s8 7 3 12l-2 2H9ZM10 17v5M9 7h.01M13 7h.01M8 10h.01M12 10h.01M10 13h.01'],
  'sport-ping-pong': ['M14 15a7 7 0 1 0-5-3l-5 5 3 3 5-5ZM5 5l10 8M19 18a2 2 0 1 0 0 4 2 2 0 0 0 0-4'],
  'sport-tennis': ['M16 14c-3 3-7 3-9 1s-2-6 1-9 7-3 9-1 2 6-1 9ZM8 15l-5 6M10 5l8 8M7 8l8 8M7 12l7-8M11 16l7-8'],
  'sport-jiu-jitsu': ['m8 3-5 5 3 4 2-2v11h8V10l2 2 3-4-5-5M8 3l4 7 4-7M8 15h8M12 15l-2 6m2-6 3 5'],
  'sport-wrestling': ['M7 5a2 2 0 1 0 0 4 2 2 0 0 0 0-4M17 5a2 2 0 1 0 0 4 2 2 0 0 0 0-4M7 11l5 2 5-2M7 11l-2 5-2 5m4-6 3 6M17 11l2 5 2 5m-4-6-3 6'],
  'sport-workout': ['M3 3h18M4 3v18M20 3v18M8 4v5l4 3 4-3V4M12 12v5l-3 4m3-4 3 4M12 5a2 2 0 1 0 0 4 2 2 0 0 0 0-4'],
  'sport-skiing': ['M15 3a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3M12 7l-4 5 6 2-3 5M12 7l3 3h5M8 12l-3 6M18 10l-2 9M2 21h17l3-2'],
  'sport-skating': ['M7 3h6v7l6 2c3 1 3 5 0 5H5V9l2-1ZM7 17v4m10-4v4M3 21h17l2-2M13 10l-3 1m6 1-3 1'],
  'sport-gymnastics': ['M7 2v9m10-9V2M7 11a4 4 0 1 0 0 8 4 4 0 0 0 0-8M17 11a4 4 0 1 0 0 8 4 4 0 0 0 0-8'],
  'sport-stretching': ['M13 3a2 2 0 1 0 0 4 2 2 0 0 0 0-4M12 9l-2 6 5 6M12 10l5 3 4-3M10 15l-7 6M11 11l-6 2'],
  'sport-athletics': ['M4 20V8a5 5 0 0 1 10 0v12M8 20V8a1 1 0 0 1 2 0v12M18 20V8M22 20V8M3 16h20'],
  'sport-pole': ['M15 2v20M9 4a2 2 0 1 0 0 4 2 2 0 0 0 0-4M8 10l7-3M8 10l2 6 5 3M10 16l-7 4M9 12l6 1'],
};

export const hasSportGlyph = name => Object.hasOwn(paths, name);
export const SportGlyph = ({ name, size, strokeWidth, ...rest }) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={strokeWidth}
    strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" {...rest}>
    {paths[name].map((d, i) => <path key={i} d={d} />)}
  </svg>
);
