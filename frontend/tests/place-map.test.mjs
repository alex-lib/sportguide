import assert from 'node:assert/strict';
import test from 'node:test';
import { placeMap } from '../src/utils/placeMap.js';

test('place links and Leaflet use the same coordinates, including Yandex and 2GIS pins', () => {
  const google = 'https://maps.google.com/?q=51.694235,39.227656';
  const point = placeMap(google);
  assert.deepEqual(point.position, [51.694235, 39.227656]);
  assert.equal(point.google, google);
  assert.equal(point.twoGis, 'https://2gis.ru/geo/39.227656,51.694235');
  const yandex = new URL(point.yandex);
  assert.equal(yandex.origin, 'https://yandex.ru');
  assert.equal(yandex.searchParams.get('ll'), '39.227656,51.694235');
  assert.equal(yandex.searchParams.get('pt'), '39.227656,51.694235');
});

test('missing or invalid coordinates do not create pins or map links', () => {
  for (const value of [null, '', 'Координаты места не указаны', '?q=12,', '?q=1,2.3.4', '?q=91,2', '?q=1,-181']) {
    assert.equal(placeMap(value), null);
  }
});
