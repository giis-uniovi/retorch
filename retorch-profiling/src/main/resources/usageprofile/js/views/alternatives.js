/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* View: the alternatives card, with the filters (provider, type, region), the chart options (oversubscription, metric, sort) and the
   chart with the cost of every alternative shown. The controls are synchronised, never rebuilt unless their texts change, so a render
   does not take the keyboard focus away from the control that triggered it.
   vm: {providers: [{name, on}], kinds: [kind], regions: [region], filters: {kind, region}, showOver, metric, sort,
   rows: [{label, provider, kind, used, over}] (the chart, in the order shown), ids: [alternative id] (same order), onSelect(id): click on a bar}. */
const AlternativesView = (() => {
  let root = null;

  const mount = (rootEl) => { root = rootEl; };

  const renderControls = (vm) => {
    const all = [['', I18n.t('filter.all')]];
    const boxes = View.$(root, 'providerBoxes');
    const key = JSON.stringify(vm.providers.map((p) => p.name)) + Theme.effective(); // the icons depend on the theme
    if (boxes.dataset.options !== key) {
      Html.set(boxes, Html.join(vm.providers.map((p) => Html.t`<label class="chk"><input type="checkbox" data-act="provider" value="${p.name}"> ${Icons.img(p.name)}${p.name}</label>`), ' '));
      boxes.dataset.options = key;
    }
    for (const [i, input] of boxes.querySelectorAll('input').entries()) { input.checked = vm.providers[i].on; }
    View.syncSelect(View.$(root, 'kind'), [...all, ...vm.kinds.map((k) => [k, I18n.t(`kind.${k}`)])], vm.filters.kind);
    View.syncSelect(View.$(root, 'region'), [...all, ...vm.regions.map((r) => [r, r])], vm.filters.region);
    View.$(root, 'showOver').checked = vm.showOver;
    View.syncSelect(View.$(root, 'metric'), ['usd', 'pct'].map((m) => [m, I18n.t(`metric.${m}`)]), vm.metric);
    View.syncSelect(View.$(root, 'sort'), ['cost', 'provider', 'over'].map((k) => [k, I18n.t(`sort.${k}`)]), vm.sort);
  };

  const renderChart = (vm) => {
    const {rows} = vm;
    const pct = vm.metric === 'pct';
    const f = Charts.fonts('compare');
    const formatter = pct ? Fmt.pct : Fmt.usd;
    const colors = Theme.colors().series;
    const stacks = [{name: I18n.t('alt.used'), color: colors.used, pattern: 'solid', values: rows.map((r) => r.used)}];
    if (vm.showOver) {
      stacks.push({name: I18n.t('alt.over'), color: colors.over, pattern: Charts.PHASE_PATTERNS.oversubscription,
        values: rows.map((r) => r.over)});
    }
    Charts.setHeight('compare', Math.max(f.root * 16, rows.length * f.root * 2.1 + f.root * 6));
    const totals = rows.map((r) => r.used + r.over);
    const chart = Charts.stacked('compare', {
      categories: rows.map((r) => r.label), providers: rows.map((r) => r.provider),
      kinds: rows.map((r) => r.kind), stacks, horizontal: true, format: formatter,
      axisName: I18n.t(pct ? 'alt.axisPct' : 'alt.axisUsd'),
      description: `${I18n.t('alt.title')}. ${I18n.t('desc.compare', {n: rows.length, min: formatter(totals.length ? Math.min(...totals) : 0),
        max: formatter(Math.max(...totals, 0))})}`
    });
    chart.on('click', (p) => { vm.onSelect(vm.ids[p.dataIndex]); });
  };

  const render = (vm) => {
    renderControls(vm);
    renderChart(vm);
  };

  return {mount, render};
})();
