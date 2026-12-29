/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* View: the breakdown of the selected alternative: key figures, stacked bars (TJob x phase, or phase x cloud object) with their
   tabs, and the donut charts by phase and by cloud object, each with its data table.
   vm: {alt, label, (provider and kind of alt give the icons of the title) over: oversubscription cost, group: 'phase'|'object' (the tab), phases: [{key, cost}] (only the ones with cost),
   objects: [{key, cost}], categories: [key] and stackKeys: [key] of the bars, values: [[cost per category] per stack key]}. */
const DetailView = (() => {
  const slice = (style, cost) => ({name: style.name, value: cost, color: style.color, pattern: style.pattern});

  let root = null;

  const mount = (rootEl) => { root = rootEl; };

  const phaseName = (p) => I18n.t(`phase.${p}`);

  const kpis = (vm) => {
    const a = vm.alt;
    Html.set(View.$(root, 'detailKpis'), [
      [I18n.t('detail.total'), Fmt.usd(a.total)], [I18n.t('detail.used'), Fmt.usd(a.total - vm.over)],
      [I18n.t('detail.over'), Fmt.usd(vm.over) + (a.total ? ` (${Fmt.num(100 * vm.over / a.total, 0)}%)` : '')],
      [I18n.t('detail.price'), a.kind === 'VM' ? `${Fmt.usd(a.hourlyPrice)} ${I18n.t('detail.perHour')}` : I18n.t('detail.perUse')]
    ].map((k) => View.kpiCard(k[0], k[1])));
  };

  const pies = (vm) => {
    const entries = [
      ['byPhase', 'detail.byPhase', vm.phases.map((e) => slice(View.phaseStyle(e.key), e.cost))],
      ['byObject', 'detail.byObject', vm.objects.map((e, n) => slice(View.objectStyle(e.key, n), e.cost))]];
    for (const p of entries) {
      const total = p[2].reduce((s, e) => s + e.value, 0);
      Charts.pie(p[0], p[2], I18n.t(p[1]));
      Charts.dataTable(`${p[0]}Data`, I18n.t(p[1]), [I18n.t('data.metric'), I18n.t('data.usd'), '%'],
        p[2].map((e) => [e.name, Fmt.usd(e.value), Fmt.num(total ? 100 * e.value / total : 0, 1)]));
    }
  };

  /* Stacked bars: X = TJob stacked by phase, or X = phase stacked by cloud object. */
  const breakdown = (vm) => {
    const byPhase = vm.group === 'phase';
    const stacks = vm.stackKeys.map((s, n) => Object.assign(byPhase ? View.phaseStyle(s) : View.objectStyle(s, n), {values: vm.values[n]}));
    const labels = byPhase ? vm.categories : vm.categories.map(phaseName);
    const title = I18n.t(byPhase ? 'detail.tabPhase' : 'detail.tabObject');
    Charts.stacked('byTjob', {categories: labels, stacks, horizontal: false, description: `${title}. ${I18n.t('desc.breakdown')}`});
    View.stackTable('byTjobData', title, I18n.t(byPhase ? 'data.tjob' : 'detail.byPhase'), labels, stacks);
  };

  const render = (vm) => {
    if (!vm.alt) { return; }
    Html.set(View.$(root, 'detailTitle'), Html.t`${Icons.both(vm.alt.provider, vm.alt.kind)}${vm.label} (${vm.alt.region})`);
    kpis(vm);
    pies(vm);
    breakdown(vm);
    Html.set(View.$(root, 'tabs'), View.tabs('group', vm.group, [['phase', 'detail.tabPhase'], ['object', 'detail.tabObject']]));
  };

  return {mount, render};
})();
