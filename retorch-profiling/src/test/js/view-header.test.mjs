/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {assertExpected, openPage} from './helpers/page.mjs';

test('the header shows the application, its branch and the preferences, and the summary the warnings and the key figures', () => {
  const page = openPage({app: '<svg>logo</svg>', hash: '#theme=light'});
  assert.equal(page.document.title, 'petclinic · Nightly · app.title');
  assertExpected('header', {header: page.outline('#top'), summary: page.outline('#summary')});
  assert.equal(page.find('#langGroup').style['--i'], 1);
  assert.equal(page.find('#themeGroup').style['--i'], 0);
  assert.equal(page.find('#themeGroup label').getAttribute('title'), 'theme.light');
});

test('the header leaves out what the execution does not know and links only https addresses', () => {
  const unknown = openPage({report: {sut: undefined, plan: '', warnings: []}});
  assert.equal(unknown.document.title, 'app.title');
  assert.ok(unknown.find('#facts').hidden);
  assert.ok(unknown.find('#appLogo').hidden);
  const insecure = openPage({report: {sut: {name: 'shop', url: 'x https://example.org'}}, app: '<svg/>'});
  assert.deepEqual(insecure.outline('#facts'), ['head.sut shop']);
  assert.deepEqual(openPage({report: {sut: {}}, app: '<svg/>'}).outline('#appLogo'), ['<head.appLogo>']);
});
