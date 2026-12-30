/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {assertExpected, openPage} from './helpers/page.mjs';
import {report} from './helpers/report.mjs';

/* What the user does, the part of the link it writes and the charts that are drawn again. */
const EVERY_CHART = ['usage', 'graphChart', 'graphContChart', 'compare', 'cmpChart', 'byPhase', 'byObject', 'byTjob', 'simChart'];
const DETAIL = ['byPhase', 'byObject', 'byTjob'];
const ACTIONS = [
  ['selects a TJob', (page) => page.click('[data-node="login"]'), 'node=login', ['graphChart', 'graphContChart']],
  ['chooses the resource of the containers', (page) => page.click('[value="cpu"]'), 'cont=cpu', ['graphContChart']],
  ['selects an alternative', (page) => page.click('[data-select="aws/m5"]'), 'alt=aws%2Fm5', DETAIL],
  ['chooses the language', (page) => page.click('[value="es"]'), 'lang=es', EVERY_CHART],
  ['chooses the theme', (page) => page.click('[value="dark"]'), 'theme=dark', EVERY_CHART],
  ['hides the oversubscription', (page) => page.click('#showOver'), 'over=0', ['compare']],
  ['chooses the metric', (page) => page.choose('#metric', 'pct'), 'metric=pct', ['compare']],
  ['chooses the order', (page) => page.choose('#sort', 'over'), 'sort=over', ['compare']],
  ['compares by TJob', (page) => page.click('#cmpTabs [data-v="tjob"]'), 'cmpgroup=tjob', ['cmpChart']],
  ['breaks down by object', (page) => page.click('#tabs [data-v="object"]'), 'group=object', DETAIL],
  ['compares everything', (page) => page.click('[data-helper="all"]'), 'cmp=all', ['cmpChart']],
  ['removes one from the comparison', (page) => page.click('[data-cmp="aws/farm"]'), 'cmpids=az%2FD2%2Caws%2Ffargate%2Caz%2FD4%2Caws%2Fm5%2Cibm%2Fbx2', ['cmpChart']],
  ['hides a provider', (page) => page.click('[data-act="provider"][value="IBM"]'), 'noprov=IBM', ['compare']],
  ['filters by type', (page) => page.choose('#kind', 'VM'), 'kind=VM', ['compare']],
  ['filters by region', (page) => page.choose('#region', 'ireland'), 'region=ireland', ['compare']],
  ['edits the projection', (page) => { page.type('#simRuns', '9'); page.tick(120); }, 'runs=9', ['simChart']],
  ['chooses the purchase option', (page) => { page.choose('#simBuy', '1-NO_UPFRONT'); page.tick(120); }, 'buy=1-NO_UPFRONT', ['simChart']]
];

test('every action is written to the link, draws only what it changes, and the link opens the same page', () => {
  const page = openPage();
  assert.deepEqual(page.redrawn(), EVERY_CHART.filter((id) => id !== 'graphContChart'));
  page.choose('#sort', 'cost');
  assert.deepEqual([page.window.url, page.redrawn()], [undefined, []], 'nothing changes');
  for (const [name, act, part, redrawn] of ACTIONS) {
    act(page);
    assert.ok(page.window.url.slice(1).split('&').includes(part), `${name}: ${page.window.url}`);
    assert.deepEqual(page.redrawn(), redrawn, name);
    assert.deepEqual(page.everything(), openPage({hash: page.window.url}).everything(), name);
  }
});

test('only the preferences that the user chooses are remembered, not the ones of a link', () => {
  const page = openPage({hash: '#lang=fr&theme=dark'});
  assert.deepEqual([page.document.documentElement.lang, page.document.documentElement.getAttribute('data-theme')], ['fr', 'dark']);
  assert.deepEqual(page.stored, {});
  page.follow('#lang=de&theme=light');
  assert.deepEqual([page.document.documentElement.lang, page.document.documentElement.getAttribute('data-theme')], ['de', 'light']);
  page.click('#showOver');
  assert.deepEqual(page.stored, {});
  page.click('[value="es"]');
  page.click('[value="dark"]');
  assert.deepEqual(page.stored, {'retorch.lang': 'es', 'retorch.theme': 'dark'});
  const again = openPage({stored: page.stored});
  assert.equal(again.text('h1'), 'es:app.title');
  assert.equal(again.document.documentElement.getAttribute('data-theme'), 'dark');
});

test('the automatic theme follows the system and a chosen theme does not', () => {
  const page = openPage({dark: true});
  const colour = () => page.chart('usage').option.textStyle.color;
  assert.equal(colour(), 'dark --muted');
  page.redrawn();
  page.systemTheme(false);
  assert.equal(colour(), '--muted');
  assert.deepEqual(page.redrawn(), EVERY_CHART.filter((id) => id !== 'graphContChart'));
  page.click('[value="light"]');
  page.redrawn();
  page.systemTheme(true);
  assert.deepEqual(page.redrawn(), []);
  const without = openPage({mediaListener: null, stored: {'retorch.theme': 'blue'}});
  assert.equal(without.document.documentElement.getAttribute('data-theme'), 'light');
  assert.ok(without.find('[name="theme"][value="auto"]').checked);
});

test('another contrast of the system draws the charts again with its colours', () => {
  const page = openPage();
  page.redrawn();
  page.systemContrast();
  assert.deepEqual(page.redrawn(), EVERY_CHART.filter((id) => id !== 'graphContChart'));
});

test('following a link applies it and gives the default to what it does not say, except the language and the theme', () => {
  const page = openPage({hash: '#metric=pct'});
  page.click('[value="es"]');
  page.click('[value="dark"]');
  page.type('#simRuns', '9');
  page.redrawn();
  page.follow('#sort=over&node=login&cont=cpu');
  page.tick(2000);
  assert.deepEqual(page.window.url.slice(1).split('&'), ['lang=es', 'theme=dark', 'node=login', 'sort=over', 'cont=cpu']);
  assert.equal(page.find('#simRuns').value, '4', 'the edit that was pending is discarded');
  assert.equal(page.announced(), '');
  assert.deepEqual(page.redrawn(), ['graphChart', 'graphContChart', 'compare', 'simChart']);
  assert.deepEqual(page.everything(), openPage({hash: page.window.url}).everything());
  page.type('#simRuns', '9');
  page.follow('#runs=5');
  assert.deepEqual(page.redrawn(), ['graphChart', 'compare', 'simChart']);
  page.type('#simRuns', '9');
  page.follow('#runs=6');
  assert.deepEqual(page.redrawn(), ['simChart']);
  page.follow('#sort=over');
  page.follow('');
  assert.deepEqual(page.redrawn(), ['compare', 'simChart', 'compare']);
  assert.equal(page.window.url, '#lang=es&theme=dark');
  page.click('[value="en"]');
  page.click('[value="auto"]');
  assert.equal(page.window.url, '/profile.html?v=1');
});

test('the skip link goes to the content without changing what the page shows', () => {
  const page = openPage({hash: '#lang=fr&metric=pct&node=login&runs=9'});
  const before = page.everything();
  page.redrawn();
  page.follow(page.find('.skip-link').getAttribute('href'));
  assert.deepEqual(page.everything(), before);
  assert.deepEqual(page.redrawn(), []);
  assert.deepEqual(page.window.url.slice(1).split('&'), ['lang=fr', 'node=login', 'metric=pct', 'runs=9'], 'the link of the view is written again');
  assert.ok(!page.find('#content').hasAttribute('tabindex'), 'a click on a chart would focus the content and Escape would not close the panel');
});

test('selecting a TJob from the list moves the focus to its panel and closing the panel gives it back', () => {
  const page = openPage();
  const focused = () => page.document.activeElement;
  const login = page.find('[data-node="login"]');
  page.click('[data-node="login"]');
  assert.equal(focused(), page.find('#graphPanelTitle'));
  assert.equal(page.announced(), 'graph.selected id=login n=2');
  page.click('#graphClose');
  assert.equal(focused(), login);
  assert.equal(page.announced(), 'graph.closed');
  page.click('[data-node="checkout"]');
  page.document.body.focus();
  page.press('Escape');
  assert.ok(page.find('#graphPanel').hidden);
  page.click('[data-node="checkout"]');
  page.find('#simRuns').focus();
  page.press('Escape');
  assert.ok(!page.find('#graphPanel').hidden, 'Escape in another card does nothing');
  page.find('#graphPanelTitle').focus();
  page.press('a');
  assert.ok(!page.find('#graphPanel').hidden);
  page.press('Escape');
  assert.ok(page.find('#graphPanel').hidden);
  assert.equal(focused(), page.find('[data-node="checkout"]'));
  page.press('Escape');
  assert.equal(page.window.url, '/profile.html?v=1');
});

test('an alternative is selected from its button, its row or its bar, and ticking it only compares it', () => {
  const page = openPage();
  const selected = () => [page.text('#detailTitle'), page.announced()];
  page.click('#table [data-id="aws/m5"]');
  assert.deepEqual(selected(), ['AWS · m5 [ireland] (ireland)', 'AWS · m5 [ireland]: $1.75']);
  page.click('[data-select="az/D4"]');
  assert.deepEqual(selected(), ['Azure · D4 [north] (north)', 'Azure · D4 [north]: $1.50']);
  page.chart('compare').fire('click', {dataIndex: 0});
  assert.deepEqual(selected(), ['Azure · D2 [west] (west)', 'Azure · D2 [west]: $0.750']);
  const box = page.find('[data-cmp="ibm/bx2"]');
  page.click('[data-cmp="ibm/bx2"]');
  assert.equal(page.text('#live'), '', 'the message is emptied first, so that the same text is read again');
  assert.deepEqual(selected(), ['Azure · D2 [west] (west)', 'cmp.selected n=6']);
  assert.equal(page.find('[data-cmp="ibm/bx2"]'), box);
  for (const [helper, compared] of [['none', 0], ['all', 6], ['cheapest', 5]]) {
    page.click(`[data-helper="${helper}"]`);
    assert.equal(page.announced(), 'cmp.selected n=' + compared);
  }
});

test('a render keeps the keyboard focus on the control in use, created again or not', () => {
  const page = openPage({report: {alternatives: [report.alternatives[0], {...report.alternatives[1], id: 'a "quoted" id'}]}});
  const act = {'#metric': () => page.choose('#metric', 'pct'), '#table [data-cmp="az/D2"]': () => page.follow('#sort=provider')};
  const check = (control, created) => {
    const before = page.find(control);
    before.focus();
    (act[control] || (() => page.click(control)))();
    assert.equal(page.document.activeElement, page.find(control), control);
    assert.equal(page.find(control) !== before, created, control);
    assert.equal(page.document.scrolled, !created, control);
  };
  for (const control of ['#table [data-select="a \\"quoted\\" id"]', '#cmpHelpers [data-helper="none"]', '#tabs [data-v="object"]', '#cmpTabs [data-v="tjob"]', '#table [data-cmp="az/D2"]']) { check(control, true); }
  const option = page.find('#metric option');
  for (const control of ['#metric', '[data-act="provider"][value="AWS"]']) { check(control, false); }
  assert.equal(page.find('#metric option'), option);
  assert.deepEqual(page.document.querySelectorAll('#cmpTabs .on').map((tab) => tab.textContent), ['cmp.byPhase']);
  const themed = openPage({hash: '#node=login'});
  ['#table [data-select="az/D2"]', '#providerBoxes [value="AWS"]', '#graphClose', '#graphPanel [value="cpu"]'].forEach((control, i) => {
    const before = themed.find(control);
    before.focus();
    themed.systemTheme(i % 2 === 0);
    assert.ok(themed.find(control) !== before && themed.document.activeElement === themed.find(control), `a change of the system theme: ${control}`);
  });
});

test('hiding every alternative keeps the last breakdown and showing some again selects one of them', () => {
  const page = openPage();
  for (const name of ['AWS', 'IBM', 'Azure']) { page.click(`[data-act="provider"][value="${name}"]`); }
  assert.deepEqual(page.outline('#table').slice(2), []);
  assert.equal(page.text('#detailTitle'), 'Azure · D2 [west] (west)');
  page.click('[data-act="provider"][value="IBM"]');
  assert.equal(page.text('#detailTitle'), 'IBM · bx2 [madrid] (madrid)');
});

test('a resize adapts the charts and only another size of the texts draws them again', () => {
  const page = openPage({hash: '#node=login'});
  assert.deepEqual(page.redrawn(), EVERY_CHART);
  const resizes = EVERY_CHART.map((id) => page.chart(id).resizes);
  page.resize(1270, 16);
  page.tick(149);
  page.resize(1279, 16);
  page.tick(149);
  assert.deepEqual(EVERY_CHART.map((id) => page.chart(id).resizes), resizes);
  page.tick(1);
  assert.deepEqual(EVERY_CHART.map((id) => page.chart(id).resizes), resizes.map((n) => n + 1));
  assert.deepEqual(page.redrawn(), []);
  page.resize(320, 20);
  page.tick(150);
  assert.deepEqual(page.redrawn(), EVERY_CHART);
  const {textStyle, tooltip, xAxis, grid} = page.chart('usage').option;
  assert.deepEqual([textStyle.fontSize, tooltip.textStyle.fontSize, xAxis.splitNumber, grid.left, grid.right], [15, 16, 3, 96, 52]);
  assert.equal(page.chart('compare').option.yAxis.axisLabel.width, 144);
  assert.equal(page.chart('simChart').node.style.height, '480px');
  page.resize(600, 20);
  page.tick(150);
  const wide = page.chart('usage').option;
  assert.deepEqual([wide.textStyle.fontSize, wide.tooltip.textStyle.fontSize, wide.xAxis.splitNumber], [16, 17, 5]);
});

test('an edit of the projection waits for the end of the typing, survives another render and is announced once', () => {
  const page = openPage();
  const edit = (runs, wait) => { page.type('#simRuns', runs); page.tick(wait); };
  page.redrawn();
  edit('7', 119);
  edit('8', 119);
  page.click('[value="es"]');
  assert.ok(!page.redrawn().includes('simChart'));
  assert.equal(page.find('#simRuns').value, '8');
  page.tick(1);
  assert.equal(page.window.url, '#lang=es&runs=8');
  assert.deepEqual(page.redrawn(), ['simChart']);
  assert.match(page.text('#simSummary'), /^es:sim.summary/);
  edit('8', 119);
  page.click('[value="en"]');
  page.tick(1);
  assert.match(page.text('#simSummary'), /^sim.summary/, 'an edit without changes does not lose the render');
  assert.equal(page.redrawn().filter((id) => id === 'simChart').length, 1);
  page.tick(880);
  assert.equal(page.announced(), '');
  page.tick(20);
  assert.equal(page.announced(), page.text('#simSummary'));
  page.find('#live').textContent = '';
  edit('8', 2000);
  assert.equal(page.announced(), '', 'the same result is not read twice');
  assert.deepEqual(page.redrawn(), []);
  edit('9', 500);
  page.follow('');
  page.tick(2000);
  assert.equal(page.announced(), '', 'nor the result of an edit that a link replaced');
  page.redrawn();
  page.type('#simRuns', '5');
  page.click('[value="es"]');
  page.follow('');
  page.redrawn();
  edit('4', 120);
  assert.deepEqual(page.redrawn(), []);
  assert.ok(page.submit('#simForm').prevented);
});

test('a report without execution plan, measurements nor prices still opens', () => {
  const measured = openPage({report: {alternatives: []}, hash: '#node=login'});
  assert.deepEqual(measured.outline('#graphCost'), ['graph.cost alt=', 'graph.noCost']);
  const page = openPage({report: {graph: null, alternatives: [], timeline: {t: [], cpu: [], memGb: [], diskGb: []}}});
  assert.ok(page.find('#graphCard').hidden);
  assert.equal(page.chart('usage').option.xAxis.max, 1);
  assert.equal(page.text('#simNotes .note'), 'sim.noRes');
  assertExpected('empty', {usage: page.outline('#usageData'), alternatives: page.outline('#altCard'), table: page.outline('#table'), simulator: page.outline('#simCard')});
});
