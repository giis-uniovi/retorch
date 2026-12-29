/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Manual model benchmark. Pass another js/ directory to check the same workload against an earlier version. */
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import {performance} from 'node:perf_hooks';
import {JS_DIR, load} from './helpers/load.mjs';

function profileApi(directory) {
  const scripts = fs.readFileSync(path.join(directory, 'scripts.txt'), 'utf8').split(/\r?\n/).map(line => line.trim());
  const files = scripts.slice(0, scripts.indexOf('model/profile.js') + 1).filter(file => file.startsWith('model/'));
  return load(files.map(file => path.relative(JS_DIR, path.resolve(directory, file))), ['Profile']).Profile;
}

function fixture(count, jobs) {
  const phases = ['tjob-setup', 'tjob-testexec', 'oversubscription'];
  const nodes = Array.from({length: jobs}, (_, i) => ({
    id: 't' + i, stage: i, startSec: i * 10, execSec: 8, predecessors: i ? ['t' + (i - 1)] : []
  }));
  const alternatives = Array.from({length: count}, (_, i) => {
    const items = nodes.flatMap((node, j) => phases.map((phase, k) => ({
      phase, tjob: node.id, object: 'compute', cost: ((i + 1) * (j + 1) * (k + 1) % 17) / 100
    })));
    return {id: 'a' + i, label: 'a' + i, provider: 'p' + (i % 3), region: 'r', kind: 'VM',
      items, total: items.reduce((sum, item) => sum + item.cost, 0)};
  });
  return {alternatives, graph: {nodes}, meta: {phases, kinds: ['VM', 'CONTAINER', 'BROWSER_SERVICE'], objects: ['compute', 'storage', 'browser']}};
}

function query(profile) {
  const list = profile.sorted(profile.alternatives({}), 'over');
  const costs = profile.costTable(list, 'tjob');
  const phases = profile.costBy(list[0], 'phase').map(entry => entry.key);
  const matrix = profile.matrix(list[0], 'tjob', 'phase', costs.keys, phases);
  return {ids: list.map(alt => alt.id), costs, matrix, span: profile.span(),
    ends: profile.ganttLayout().rows.map(row => row.end)};
}

function measure(api, data, iterations) {
  const profile = api.create(data);
  const output = JSON.stringify(query(profile));
  const times = [];
  for (let i = 0; i < 12; i++) {
    const start = performance.now();
    for (let j = 0; j < iterations; j++) { query(profile); }
    if (i >= 3) { times.push((performance.now() - start) / iterations); }
  }
  times.sort((a, b) => a - b);
  return {output, median: times[4].toFixed(3)};
}

const current = profileApi(JS_DIR);
const previous = process.argv[2] && profileApi(process.argv[2]);
for (const [count, jobs, iterations] of [[5, 5, 100], [60, 100, 1]]) {
  const data = fixture(count, jobs);
  const result = measure(current, data, iterations);
  console.log(count + ' alternatives x ' + jobs + ' jobs, median ' + result.median + ' ms per query');
  if (previous) {
    const baseline = measure(previous, data, iterations);
    assert.ok(baseline.output === result.output, 'query outputs differ');
    console.log('  previous ' + baseline.median + ' ms, matching output');
  }
}
