const mint = {
  land: '#e9f2ee', block: '#e1ebe7', green: '#b4e3bf', park: '#96d8b6', water: '#92d4e4',
  building: '#cbdcd7', outline: '#bdcec9', road: '#ffffff', main: '#fffdf5', rim: '#c6d5d2',
  ink: '#536c6d', waterInk: '#287997', halo: '#f0f8f6',
};

const midnight = {
  land: '#131b2b', block: '#1c2738', green: '#184740', park: '#11534e', water: '#0a354e',
  building: '#27364b', outline: '#324259', road: '#3b4e65', main: '#677b96', rim: '#152233',
  ink: '#bfcee1', waterInk: '#83c8ea', halo: '#192636',
};

const match = (...values) => ['in', ['get', 'class'], ['literal', values]];
const zoom = (...stops) => ['interpolate', ['linear'], ['zoom'], ...stops];
const mainRoad = match('motorway', 'primary', 'secondary', 'trunk', 'tertiary');

// Both styles use identical sources and layer IDs so MapLibre can update just the paint.
export function mapStyle(theme) {
  const colors = theme === 'dark' ? midnight : mint;
  const layers = [{ id: 'land', type: 'background', paint: { 'background-color': colors.land } }];
  const add = (id, sourceLayer, type, paint, extra = {}) => {
    layers.push({ id, type, source: 'city', 'source-layer': sourceLayer, paint, ...extra });
  };
  const area = (id, color, filter) => add(id, id, 'fill', { 'fill-color': color }, filter ? { filter } : {});
  area('landuse', colors.block, match('residential', 'commercial', 'retail', 'industrial'));
  area('landcover', colors.green, match('wood', 'grass', 'scrub', 'farmland', 'forest', 'meadow'));
  area('park', colors.park);
  add('grass', 'landuse', 'fill', { 'fill-color': colors.green }, {
    filter: match('park', 'recreation_ground', 'grass', 'pitch', 'cemetery', 'stadium', 'garden', 'forest', 'village_green', 'allotments'),
  });
  area('water', colors.water);
  add('river', 'waterway', 'line', { 'line-color': colors.water, 'line-width': zoom(10, .6, 15, 4, 19, 10) });

  const road = (id, color, width, filter, minzoom = 8, extra = {}) => {
    add(id, 'transportation', 'line', { 'line-color': color, 'line-width': width, ...extra }, {
      filter, minzoom, layout: { 'line-cap': 'round', 'line-join': 'round' },
    });
  };
  road('rail', colors.rim, zoom(10, 1, 16, 3), match('rail'), 10, { 'line-dasharray': [2, 1.5] });
  road('path', colors.rim, zoom(13, .55, 17, 2.4), match('path', 'pedestrian', 'track'), 13, { 'line-dasharray': [2, 2] });
  road('minor', colors.road, zoom(11, .6, 13, 2.7, 15, 7, 18, 28), match('minor', 'service', 'unclassified', 'residential', 'living_street'), 11);
  road('outline', colors.rim, zoom(10, 2, 13, 6.6, 15, 13, 18, 48), mainRoad);
  road('main', colors.main, zoom(10, 1.1, 13, 4.7, 15, 11, 18, 45), mainRoad);
  add('house', 'building', 'fill', {
    'fill-color': colors.building, 'fill-outline-color': colors.outline, 'fill-opacity': zoom(12, 0, 13, .85, 15, 1),
  }, { minzoom: 12 });

  const label = (id, source, minzoom, size, filter, line = false) => {
    const water = source === 'water_name';
    add(id, source, 'symbol', {
      'text-color': water ? colors.waterInk : colors.ink,
      'text-halo-color': water ? colors.water : colors.halo, 'text-halo-width': 1.45,
    }, {
      minzoom, ...(filter ? { filter } : {}),
      layout: {
        'text-field': id === 'numbers' ? ['to-string', ['get', 'housenumber']] : ['coalesce', ['get', 'name:ru'], ['get', 'name'], ''],
        'text-font': ['Noto Sans Regular'], 'text-size': size, 'symbol-placement': line ? 'line' : 'point',
        'symbol-spacing': 320, 'text-padding': 4, 'text-max-width': 10,
      },
    });
  };
  label('numbers', 'housenumber', 16, 10);
  label('streets', 'transportation_name', 13, zoom(13, 10, 16, 13), ['!', mainRoad], true);
  label('parks', 'park', 14, 12, ['<', ['length', ['coalesce', ['get', 'name'], '']], 26]);
  label('water-labels', 'water_name', 10, 13);
  label('boulevards', 'transportation_name', 10, zoom(10, 10, 14, 12, 17, 15), mainRoad, true);
  label('areas', 'place', 9, zoom(10, 12, 14, 15), match('quarter', 'suburb', 'neighbourhood', 'town', 'village'));
  return {
    version: 8,
    glyphs: 'https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf',
    sources: { city: { type: 'vector', url: 'https://tiles.openfreemap.org/planet' } },
    layers,
  };
}
