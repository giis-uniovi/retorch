/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const SimulatorResults = (() => {
  const num = (v, digits) => Number.isFinite(v) ? Fmt.num(v, digits) : '–';

  const {calc} = Simulation;
  const t = (key, params) => I18n.t(key, params);
  let root = null;
  const el = (id) => View.$(root, id);
  const mount = (rootEl) => { root = rootEl; };
  /* ---- text helpers ---- */
  const termLabel = (n) => t(n === 1 ? 'sim.year' : 'sim.years', {n});

  const buyLabel = (key) => {
    if (key === 'od') { return t('sim.buy.od'); }
    const parts = key.split('-');
    return t('sim.buy.res', {term: termLabel(Number(parts[0])), pay: t(`sim.pay.${parts[1]}`)});
  };

  const modeLabel = (row, p) => {
    const base = {
      perRun: () => t('sim.mode.perRun'), perUse: () => t('sim.mode.perUse'),
      od24: () => t('sim.mode.od24'), odHours: () => t('sim.mode.odHours', {h: Fmt.num(p.hours, 1)}),
      res: () => `${buyLabel(p.buy)}, 24x7`
    }[row.mode]();
    return row.missing ? `${base} · ${t('sim.mode.noRes')}` : base;
  };

  const utilText = (row) => {
    if (row.util === null) { return Html.t`–`; }
    const nofit = row.fits ? '' : Html.t` · <b class="nofit">${t('sim.nofit')}</b>`;
    const percent = `${Fmt.num(row.util * 100, 0)} %`;
    return Html.t`${percent}${nofit}`;
  };

  /* The sentence with the cheapest option (also read aloud when the inputs change). */
  const summary = (vm) => {
    const {best} = vm.model;
    if (!best) { return ''; }
    return t('sim.summary', {alt: vm.labelOf(best.alt), month: Fmt.usd(best.monthly), year: Fmt.usd(best.monthly * 12)});
  };

  /* ---- results ---- */
  const cell = (key, text, cls) => {
    const attr = cls ? Html.t` class="${cls}"` : '';
    return Html.t`<td${attr} data-label="${t(key)}">${text}</td>`;
  };

  /* keys: header texts; the ones in `numeric` are right aligned like their cells. */
  const head = (keys, numeric) => {
    const cells = keys.map((k) => Html.t`<th scope="col"${numeric.includes(k) ? Html.raw(' class="num"') : ''}>${t(k)}</th>`);
    return Html.t`<thead><tr>${cells}</tr></thead>`;
  };

  const resultsTable = (vm) => {
    const rows = vm.model.rows.map((r) => {
      const isBest = r === vm.model.best;
      const tag = isBest ? Html.t`<span class="tag">${t('sim.cheapest')}</span>` : '';
      return Html.t`<tr${isBest ? Html.raw(' class="best"') : ''}><th scope="row">${vm.labelOf(r.alt)}${tag}</th>${
        cell('sim.col.mode', modeLabel(r, vm.sim))}${cell('sim.col.month', Fmt.usd(r.monthly), 'num')}${cell('sim.col.year', Fmt.usd(r.monthly * 12), 'num')}${
        cell('sim.col.util', utilText(r), 'num')}</tr>`;
    });
    Html.set(el('simTable'), Html.t`<caption class="vh">${t('sim.cap')}</caption>${
      head(['sim.col.alt', 'sim.col.mode', 'sim.col.month', 'sim.col.year', 'sim.col.util'], ['sim.col.month', 'sim.col.year', 'sim.col.util'])}<tbody>${rows}</tbody>`);
  };

  const notes = (vm) => {
    const p = vm.sim;
    const list = [];
    if (!vm.hasReservations) { list.push(['note', t('sim.noRes')]); }
    if (vm.hasReservations && p.pattern === 'perRun' && p.buy !== 'od') { list.push(['note', t('sim.resNotApplied')]); }
    if (p.pattern !== 'perRun' && vm.model.rows.some((r) => !Simulation.isVm(r.alt))) { list.push(['note', t('sim.containerNote')]); }
    const misfit = vm.model.rows.filter((r) => !r.fits).length;
    if (misfit) {
      list.push(['warn', t('sim.nofitWarn', {n: misfit, runs: Fmt.num(p.runs, 1), dur: Fmt.dur(vm.durationSec),
        h: Fmt.num(calc.availableHours(p.pattern, p.hours), 1)})]);
    }
    return list.map((n) => Html.t`<div class="${n[0]}">${n[1]}</div>`);
  };

  const verdictText = (row) => {
    if (!row.priced) { return t('sim.be.none'); }
    return t({yes: 'sim.be.yes', not: 'sim.be.not', never: 'sim.be.never'}[row.verdict]);
  };

  const breakEvenTable = (vm) => {
    if (!vm.breakEven.length) { Html.set(el('simBe'), ''); return; }
    const body = vm.breakEven.map((r) => Html.t`<tr><th scope="row">${vm.labelOf(r.alt)}</th>${cell('sim.be.always', r.priced ? Fmt.usd(r.always) : '–', 'num')}${
        cell('sim.be.perRun', Fmt.usd(r.perRun), 'num')}${cell('sim.be.runs', r.priced ? num(r.runs, 1) : '–', 'num')}${
        cell('sim.be.max', num(r.max, 0), 'num')}${cell('sim.be.verdict', verdictText(r))}</tr>`);
    Html.set(el('simBe'), Html.t`<caption class="vh">${t('sim.be.cap')}</caption>${
      head(['sim.col.alt', 'sim.be.always', 'sim.be.perRun', 'sim.be.runs', 'sim.be.max', 'sim.be.verdict'],
        ['sim.be.always', 'sim.be.perRun', 'sim.be.runs', 'sim.be.max'])}<tbody>${body}</tbody>`);
  };

  const renderResults = (vm) => {
    el('simSummary').textContent = summary(vm);
    Html.set(el('simNotes'), notes(vm));
    resultsTable(vm);
    el('simBeIntro').textContent = t('sim.be.intro', {buy: buyLabel(vm.sim.buy)});
    breakEvenTable(vm);
  };

  return {mount, render: renderResults, summary, buyLabel};
})();
