/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* View: the panel below the execution graph with the details of the selected TJob: stage, predecessors, resources, tests executed,
   the chart per container, measurements, containers and the cost of the TJob in the selected alternative. It is hidden until a TJob
   is selected. Three renders, so that a change only rewrites what it affects: render (the whole panel), renderCost (another
   alternative selected: the cost section only, the open containers stay open) and renderChart (another resource for the chart).
   vm: {node: graph node or null, label: label of the selected alternative, provider and kind: its icons, cost: total and phase rows, duration, measured, containerTotals, contMetric: 'storage'|'mem'|'cpu'}. */
const PanelView = (() => {
  const orDash = (v, unit) => Fmt.orDash(v, (x) => `${Fmt.num(x, 2)} ${unit}`);

  /* The figures of a container, in the order of the list: label key and unit of each field of the container. */
  const FIGURES = {
    peakCpu: {label: 'graph.cCpuPeak', unit: 'vCPU'}, avgCpu: {label: 'graph.cCpuAvg', unit: 'vCPU'},
    peakMemGb: {label: 'graph.cMemPeak', unit: 'GB'}, avgMemGb: {label: 'graph.cMemAvg', unit: 'GB'},
    layerGb: {label: 'graph.layer', unit: 'GB'}, imageGb: {label: 'graph.imageSize', unit: 'GB'},
    volumeGb: {label: 'graph.volumes', unit: 'GB'}, storageGb: {label: 'graph.cStorage', unit: 'GB'}
  };
  /* What the chart above the containers can show, chosen by the user. series: the figure and its colour in the cycle of the theme. */
  const METRICS = [
    {id: 'storage', label: 'graph.sDisk', stacked: true, unit: 'GB',
      series: [{figure: 'layerGb', color: 0}, {figure: 'imageGb', color: 3}, {figure: 'volumeGb', color: 2}]},
    {id: 'mem', label: 'graph.sMem', stacked: false, unit: 'GB', series: [{figure: 'peakMemGb', color: 1}, {figure: 'avgMemGb', color: 4}]},
    {id: 'cpu', label: 'graph.sCpu', stacked: false, unit: 'vCPU', series: [{figure: 'peakCpu', color: 0}, {figure: 'avgCpu', color: 5}]}];

  let root = null;

  const mount = (rootEl) => { root = rootEl; };

  const gb = (v) => Fmt.num(v, v > 0 && v < 0.1 ? 3 : 2);

  const row = (labelKey, value) => Html.t`<dt>${I18n.t(labelKey)}</dt><dd>${value}</dd>`;

  const costRows = (vm) => {
    const all = vm.cost.total;
    if (!all) { return Html.t`<p class="muted">${I18n.t('graph.noCost')}</p>`; }
    const colors = Theme.colors().phase;
    const rows = vm.cost.rows.map((item) => {
      const {phase} = item;
      const sum = item.cost;
      const name = I18n.t(`phase.${phase}`);
      return sum > 0 ? Html.t`<tr><th scope="row"><span class="dot" aria-hidden="true" style="background:${colors[phase]}"></span>${name}</th><td>${Fmt.usd(sum)}</td></tr>` : '';
    });
    return Html.t`<table class="mini"><caption class="vh">${I18n.t('graph.cost', {alt: vm.label || ''})}</caption><tbody>${rows}<tr class="total"><th scope="row">${
      I18n.t('graph.total')}</th><td>${Fmt.usd(all)}</td></tr></tbody></table>`;
  };

  const costSection = (vm) => Html.t`<h4>${Icons.both(vm.provider, vm.kind)}${I18n.t('graph.cost', {alt: vm.label || ''})}</h4>${costRows(vm)}`;

  const withUnit = (unit) => (v) => `${Fmt.num(v, 2)} ${unit}`;

  const measures = (n, duration) => Html.t`<dl class="measures">${[row('graph.start', Fmt.orDash(n.startSec, Fmt.dur)), row('graph.setup', Fmt.orDash(n.setupSec, Fmt.dur)),
      row('graph.exec', Fmt.orDash(n.execSec, Fmt.dur)), row('graph.teardown', Fmt.orDash(n.teardownSec, Fmt.dur)),
      row('graph.duration', Fmt.orDash(duration, Fmt.dur)),
      row('graph.peakCpu', Fmt.orDash(n.peakCpu, withUnit('vCPU'))),
      row('graph.peakMem', Fmt.orDash(n.peakMemGb, withUnit('GB')))]}</dl>`;

  const testList = (n) => {
    if (!n.tests.length) { return Html.t`<p class="muted">${I18n.t('graph.noTests')}</p>`; }
    const items = n.tests.map((t) => Html.t`<li>${t}</li>`);
    return Html.t`<div class="tests-scroll" role="region" tabindex="0" aria-labelledby="graphTestsTitle"><ul class="tests">${items}</ul></div>`;
  };

  const chips = (list) => list.length ? Html.join(list.map((r) => Html.t`<span class="chip">${r}</span>`), ' ') : '–';

  /* ---- resources of the TJob: one row (card on narrow panels) per container, plus the chart ---- */
  const figureText = (c, figure) => {
    const {unit} = FIGURES[figure];
    return `${unit === 'vCPU' ? Fmt.num(c[figure], 2) : gb(c[figure])} ${unit}`;
  };

  /* One line with the key figures, always visible; the full figures are in the body of the <details>. */
  const containerSummary = (c) => {
    const figures = [`${I18n.t('graph.sCpu')} ${figureText(c, 'peakCpu')}`, `${I18n.t('graph.sMem')} ${figureText(c, 'peakMemGb')}`,
      `${I18n.t('graph.sDisk')} ${figureText(c, 'storageGb')}`];
    return Html.t`<span class="name">${c.name}</span><span class="cont-sum">${figures.join(' · ')}</span>`;
  };

  /* A container is collapsed until the user opens it (native disclosure: keyboard and screen reader support for free). */
  const containerItem = (c) => {
    const rows = Object.keys(FIGURES).map((figure) => Html.t`<dt>${I18n.t(FIGURES[figure].label)}</dt><dd>${figureText(c, figure)}</dd>`);
    const image = c.image ? Html.t`<p class="sub-name"><span class="muted">${I18n.t('graph.cImage')}:</span> ${c.image}</p>` : '';
    return Html.t`<details class="cont-item"><summary>${containerSummary(c)}</summary>${image}<dl class="measures">${rows}</dl></details>`;
  };

  const containerNotes = (n, totals) => {
    const peaks = I18n.t('graph.cPeaks', {cpu: withUnit('vCPU')(totals.peakCpu), mem: withUnit('GB')(totals.peakMemGb),
      tcpu: orDash(n.peakCpu, 'vCPU'), tmem: orDash(n.peakMemGb, 'GB')});
    const storage = I18n.t('graph.cStorageTotal', {gb: `${gb(totals.storageGb)} GB`});
    return Html.t`<p class="muted small">${peaks}</p><p class="muted small">${storage}</p>`;
  };

  const containerSection = (n, totals) => {
    const list = n.containers || [];
    const title = Html.t`<h4 id="graphContTitle">${I18n.t('graph.containers')}</h4>`;
    if (!list.length) { return Html.t`${title}<p class="muted">${I18n.t('graph.noContainers')}</p>`; }
    return Html.t`${title}${containerNotes(n, totals)}<div class="cont-list" role="group" aria-labelledby="graphContTitle">${list.map(containerItem)}</div>`;
  };

  /* Always visible, right after the tests executed and before the measurements. */
  const containerChartSection = (vm) => {
    if (!(vm.node.containers || []).length) { return Html.t``; }
    const picks = METRICS.map((m) => Html.t`<label><input type="radio" name="contMetric" data-act="cont-metric" value="${m.id}"${m.id === vm.contMetric ? Html.raw(' checked') : ''}><span>${I18n.t(m.label)}</span></label>`);
    return Html.t`<div id="graphContChartBox"><h4>${I18n.t('graph.cChart')}</h4><div class="metric-pick" role="radiogroup" aria-label="${I18n.t('graph.mLabel')}">${
      picks}</div><div class="chart cont-chart" id="graphContChart" role="img"></div></div>`;
  };

  /* One bar group per container for the chosen resource: storage stacked (layer + image + volumes), memory and CPU as peak / average.
     The list of containers holds the same figures. */
  const renderChart = (vm) => {
    if (!vm.node || !View.$(root, 'graphContChartBox')) { return; } // nodes without containers have no chart
    for (const r of root.querySelectorAll('input[name="contMetric"]')) { r.checked = r.value === vm.contMetric; }
    const list = vm.node.containers;
    const f = Charts.fonts('graphContChart');
    const m = METRICS.find((x) => x.id === vm.contMetric);
    const key = m.stacked ? 'storageGb' : m.series[0].figure;
    const largest = list.reduce((best, c) => c[key] > best[key] ? c : best, list[0]);
    const top = m.stacked ? `${gb(largest.storageGb)} GB` : `${Fmt.num(largest[key], 3)} ${m.unit}`;
    Charts.setHeight('graphContChart', Math.max(f.root * 11, list.length * f.root * (m.stacked ? 2.4 : 3.2) + f.root * 7));
    Charts.stacked('graphContChart', {
      categories: list.map((c) => c.name), horizontal: true, axisName: m.unit, grouped: !m.stacked,
      format: (v) => `${Fmt.num(v, 3)} ${m.unit}`,
      stacks: m.series.map((s, n) => ({name: I18n.t(FIGURES[s.figure].label), color: Theme.cycleColor(s.color), pattern: Charts.cyclePattern(n),
          values: list.map((c) => c[s.figure])})),
      description: `${I18n.t('graph.cChart')}. ${m.stacked
        ? I18n.t('desc.containers', {n: list.length, name: largest.name, gb: top})
        : I18n.t('desc.containersPeak', {metric: I18n.t(m.label), n: list.length, name: largest.name, v: top})}`
    });
  };

  const render = (vm) => {
    root.hidden = !vm.node;
    Charts.dispose('graphContChart');
    if (!vm.node) {
      Html.set(root, '');
      return;
    }
    const n = vm.node;
    const closeText = I18n.t('graph.close');
    const warning = vm.measured ? '' : Html.t`<div class="warn small">${I18n.t('graph.noData')}</div>`;
    const heading = Html.t`<div class="panel-head"><h3 id="graphPanelTitle" tabindex="-1">${n.id}</h3><button type="button" id="graphClose" class="icon" data-act="close-panel" title="${closeText}" aria-label="${closeText}">×</button></div><div class="muted">${
      I18n.t('graph.stage', {n: n.stage})}</div>${warning}`;
    const predecessors = n.predecessors.length ? Html.t`<h4>${I18n.t('graph.predecessors')}</h4><div>${chips(n.predecessors)}</div>` : '';
    const resources = Html.t`<h4>${I18n.t('graph.resources')}</h4><div>${chips(n.resources)}</div>`;
    const testsTitle = `${I18n.t('graph.tests')} (${n.tests.length})`;
    const tests = Html.t`<h4 id="graphTestsTitle">${testsTitle}</h4>${testList(n)}`;
    Html.set(root, Html.t`${heading}${predecessors}${resources}${tests}${containerChartSection(vm)}<h4>${
      I18n.t('graph.measures')}</h4>${measures(n, vm.duration)}${containerSection(n, vm.containerTotals)}<div id="graphCost">${costSection(vm)}</div>`);
    renderChart(vm);
  };

  /* Another alternative is selected: only the cost of the TJob changes. */
  const renderCost = (vm) => {
    const box = View.$(root, 'graphCost');
    if (box && vm.node) { Html.set(box, costSection(vm)); }
  };

  /* The heading of the panel takes the focus when a TJob is chosen from the list. */
  const focusHeading = () => {
    const heading = View.$(root, 'graphPanelTitle');
    if (heading) { heading.focus(); }
  };

  return {mount, render, renderCost, renderChart, focusHeading};
})();
