/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {load} from './helpers/load.mjs';

const {StorageAnalysis} = load(['model/storage-analysis.js'], ['StorageAnalysis']);
test('largest named image is counted once and anonymous images separately', () => {
  const c = (image, imageGb) => ({image, imageGb, layerGb: 1, volumeGb: 0});
  const list = [c('x', 4), c('x', 2), c('', 3), c('', 1)];
  assert.equal(StorageAnalysis.tjobStorage(list), 12);
  assert.equal(StorageAnalysis.tjobStorage(list.reverse()), 12);
});
