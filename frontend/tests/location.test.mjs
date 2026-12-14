import test from 'node:test';
import assert from 'node:assert/strict';
import { distanceBetween, formatDistance, requestPosition } from '../src/utils/location.js';
import { nearbyPlaces } from '../src/utils/placeMap.js';

test('straight-line distance and Russian labels', () => {
  assert.equal(distanceBetween([51.66, 39.2], [51.66, 39.2]), 0);
  assert.ok(Math.abs(distanceBetween([51.66, 39.2], [51.67, 39.2]) - 1112) < 1);
  assert.equal(formatDistance(142), '140 м');
  assert.equal(formatDistance(1000), '1 км');
  assert.equal(formatDistance(1250), '1,3 км');
});

test('nearby selection sorts across the catalog, skips missing points, keeps source order intact', () => {
  const venues = [51.7, 51.68, 51.661, 51.66].map(lat => ({ coordinates: `https://maps.google.com/?q=${lat},39.2` }));
  venues.push({ coordinates: '-' });
  const result = nearbyPlaces(venues, [51.66, 39.2], 3000);
  assert.deepEqual(result, [venues[3], venues[2], venues[1]]);
  assert.equal(nearbyPlaces(venues, [51.66, 39.2], Infinity).length, 4);
  assert.equal(venues.length, 5);
});

test('Telegram manager initializes once, reports accuracy and does not retry denial through browser', async () => {
  const manager = {
    init(done) { this.isInited = true; done(); },
    isLocationAvailable: true,
    getLocation(done) { done({ latitude: 51.66, longitude: 39.21, horizontal_accuracy: 20 }); },
  };
  const app = { platform: 'webk', LocationManager: manager, isVersionAtLeast: () => true };
  assert.deepEqual(await requestPosition(app), { position: [51.66, 39.21], accuracy: 20 });
  manager.init = () => assert.fail('already initialized');
  manager.getLocation = done => done(null);
  await assert.rejects(requestPosition(app), /Нет доступа/);
  manager.getLocation = done => done({ latitude: 100, longitude: 39 });
  await assert.rejects(requestPosition(app), /недоступна/);
});
