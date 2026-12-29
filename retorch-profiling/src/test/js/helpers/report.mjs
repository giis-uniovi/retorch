/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* A small report with the shape the generator writes: an execution of one hour, six alternatives (the cheapest first, as in the
   real reports) and four TJobs (complete, without containers, without tests and without measurements). The costs are sums of powers of two, so
   the figures of the page can be worked out by hand. */
const item = (tjob, phase, cost, object = 'compute') => ({object, tjob, phase, cost});
const alternative = (id, provider, kind, region, hourlyPrice, items, reservations = []) =>
  ({id, provider, kind, label: id.split('/')[1], region, hourlyPrice, total: items.reduce((sum, i) => sum + i.cost, 0), items, reservations});
const reservation = (termYears, payment, effectiveHourly) => ({termYears, payment, effectiveHourly});

export const report = {
  plan: 'Nightly', pricesFetchedAt: 0, durationSec: 3600, peakCpu: 3.5, peakMemGb: 6, peakDiskGb: 12,
  warnings: ['No price for <GCP>'],
  sut: {name: 'petclinic', url: 'https://example.org/petclinic', branch: 'main'},
  meta: {phases: ['COI-setup', 'tjob-setup', 'tjob-testexec', 'tjob-teardown', 'coi-teardown', 'oversubscription'],
    kinds: ['VM', 'CONTAINER', 'BROWSER_SERVICE'], objects: ['compute', 'storage', 'browser']},
  timeline: {t: [0, 1800, 3600], cpu: [0.5, 3.5, 2], memGb: [2, 6, 1], diskGb: [12, 12, 12]},
  alternatives: [
    alternative('az/D2', 'Azure', 'VM', 'west', 1, [item('(coi)', 'COI-setup', 0), item('login', 'tjob-setup', 0.125), item('login', 'tjob-testexec', 0.25), item('checkout', 'tjob-testexec', 0.125),
      item('login', 'tjob-testexec', 0.125, 'storage'), item('(idle)', 'oversubscription', 0.125)], [reservation(1, 'NO_UPFRONT', 0.75), reservation(3, 'ALL_UPFRONT', 0.5)]),
    alternative('aws/fargate', 'AWS', 'CONTAINER', 'ireland', 0, [item('login', 'tjob-testexec', 1), item('checkout', 'tjob-testexec', 0.25)]),
    alternative('az/D4', 'Azure', 'VM', 'north', 1.5, [item('login', 'tjob-testexec', 1), item('(idle)', 'oversubscription', 0.5)], [reservation(1, 'NO_UPFRONT', 1)]),
    alternative('aws/m5', 'AWS', 'VM', 'ireland', 2, [item('login', 'tjob-testexec', 1.5), item('(idle)', 'oversubscription', 0.25)]),
    alternative('aws/farm', 'AWS', 'BROWSER_SERVICE', 'oregon', 0, [item('login', 'tjob-testexec', 2, 'browser')]),
    alternative('ibm/bx2', 'IBM', 'VM', 'madrid', 2.5, [item('login', 'tjob-testexec', 2), item('(idle)', 'oversubscription', 0.5)])
  ],
  graph: {nodes: [
    {id: 'login', stage: 1, startSec: 60, setupSec: 120, execSec: 1200, teardownSec: 30, predecessors: [], resources: ['mysql', 'web'], tests: ['Login#ok', 'Login#ko'],
      peakCpu: 3, peakMemGb: 5, containers: [
        {name: 'db', image: 'mysql:8', peakCpu: 1, avgCpu: 0.05, peakMemGb: 4, avgMemGb: 3, layerGb: 0.05, imageGb: 2, volumeGb: 1, storageGb: 3.05},
        {name: 'web', image: '', peakCpu: 2, avgCpu: 1.5, peakMemGb: 4, avgMemGb: 0.5, layerGb: 0.1, imageGb: 4, volumeGb: 0, storageGb: 4.1}]},
    {id: 'search', stage: 1, startSec: 90, setupSec: 30, execSec: 300, teardownSec: 60, predecessors: [], resources: ['web'], tests: ['Search#ok'], peakCpu: 1, peakMemGb: 1},
    {id: 'checkout', stage: 2, startSec: 1500, setupSec: 60, execSec: 600, teardownSec: null, predecessors: ['login'], resources: [], tests: [],
      peakCpu: null, peakMemGb: null, containers: [{name: 'shop', peakCpu: 1, avgCpu: 1, peakMemGb: 1, avgMemGb: 1, layerGb: 1, imageGb: 0, volumeGb: 0, storageGb: 1}]},
    {id: 'report', stage: 3, startSec: null, setupSec: null, execSec: null, teardownSec: null, predecessors: ['login', 'checkout'], resources: ['mysql'], tests: ['Report#pdf'],
      peakCpu: null, peakMemGb: null}
  ]}
};
