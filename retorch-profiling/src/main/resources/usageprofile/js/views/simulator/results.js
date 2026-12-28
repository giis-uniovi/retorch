/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const SimulatorResults = (function () {
  const calc = Simulation.calc;
  const t = function (key, params) { return I18n.t(key, params); };
  let root = null;
  const el = function (id) { return View.$(root, id); };
  function mount(rootEl) { root = rootEl; }
  /* ---- text helpers ---- */
  function termLabel(n) { return t(n === 1 ? 'sim.year' : 'sim.years', {n: n}); }

  function buyLabel(key) {
    if (key === 'od') { return t('sim.buy.od'); }
    const parts = key.split('-');
    return t('sim.buy.res', {term: termLabel(Number(parts[0])), pay: t('sim.pay.' + parts[1])});
  }

  function modeLabel(row, p) {
    const base = {
      perRun: function () { return t('sim.mode.perRun'); }, perUse: function () { return t('sim.mode.perUse'); },
      od24: function () { return t('sim.mode.od24'); }, odHours: function () { return t('sim.mode.odHours', {h: Fmt.num(p.hours, 1)}); },
      res: function () { return buyLabel(p.buy) + ', 24x7'; }
    }[row.mode]();
    return row.missing ? base + ' · ' + t('sim.mode.noRes') : base;
  }

  const utilText = function (row) {
    if (row.util === null) { return '–'; }
    return Html.t`${Fmt.num(row.util * 100, 0) + ' %'}${row.fits ? '' : Html.t` · <b class="nofit">${t('sim.nofit')}</b>`}`;
  };

  /* The sentence with the cheapest option (also read aloud when the inputs change). */
  function summary(vm) {
    const best = vm.model.best;
    if (!best) { return ''; }
    return t('sim.summary', {alt: vm.labelOf(best.alt), month: Fmt.usd(best.monthly), year: Fmt.usd(best.monthly * 12)});
  }

  /* ---- results ---- */
  const cell = function (key, text, cls) {
    return Html.t`<td${cls ? Html.t` class="${cls}"` : ''} data-label="${t(key)}">${text}</td>`;
  };

  /* keys: header texts; the ones in `numeric` are right aligned like their cells. */
  const head = function (keys, numeric) {
    return Html.t`<thead><tr>${keys.map(function (k) {
      return Html.t`<th scope="col"${numeric.indexOf(k) >= 0 ? Html.raw(' class="num"') : ''}>${t(k)}</th>`;
    })}</tr></thead>`;
  };

  function resultsTable(vm) {
    const rows = vm.model.rows.map(function (r) {
      const isBest = r === vm.model.best;
      return Html.t`<tr${isBest ? Html.raw(' class="best"') : ''}><th scope="row">${vm.labelOf(r.alt)}${isBest ? Html.t`<span class="tag">${t('sim.cheapest')}</span>` : ''}</th>${
        cell('sim.col.mode', modeLabel(r, vm.sim))}${cell('sim.col.month', Fmt.usd(r.monthly), 'num')}${cell('sim.col.year', Fmt.usd(r.monthly * 12), 'num')}${
        cell('sim.col.util', utilText(r), 'num')}</tr>`;
    });
    Html.set(el('simTable'), Html.t`<caption class="vh">${t('sim.cap')}</caption>${
      head(['sim.col.alt', 'sim.col.mode', 'sim.col.month', 'sim.col.year', 'sim.col.util'], ['sim.col.month', 'sim.col.year', 'sim.col.util'])}<tbody>${rows}</tbody>`);
  }

  function notes(vm) {
    const p = vm.sim;
    const list = [];
    if (!vm.hasReservations) { list.push(['note', t('sim.noRes')]); }
    if (vm.hasReservations && p.pattern === 'perRun' && p.buy !== 'od') { list.push(['note', t('sim.resNotApplied')]); }
    if (p.pattern !== 'perRun' && vm.model.rows.some(function (r) { return !Simulation.isVm(r.alt); })) { list.push(['note', t('sim.containerNote')]); }
    const misfit = vm.model.rows.filter(function (r) { return !r.fits; }).length;
    if (misfit) {
      list.push(['warn', t('sim.nofitWarn', {n: misfit, runs: Fmt.num(p.runs, 1), dur: Fmt.dur(vm.durationSec),
        h: Fmt.num(calc.availableHours(p.pattern, p.hours), 1)})]);
    }
    return list.map(function (n) { return Html.t`<div class="${n[0]}">${n[1]}</div>`; });
  }

  const verdictText = function (row) {
    if (!row.priced) { return t('sim.be.none'); }
    return t({yes: 'sim.be.yes', not: 'sim.be.not', never: 'sim.be.never'}[row.verdict]);
  };

  function breakEvenTable(vm) {
    if (!vm.breakEven.length) { Html.set(el('simBe'), ''); return; }
    const num = function (v, digits) { return isFinite(v) ? Fmt.num(v, digits) : '–'; };
    const body = vm.breakEven.map(function (r) {
      return Html.t`<tr><th scope="row">${vm.labelOf(r.alt)}</th>${cell('sim.be.always', r.priced ? Fmt.usd(r.always) : '–', 'num')}${
        cell('sim.be.perRun', Fmt.usd(r.perRun), 'num')}${cell('sim.be.runs', r.priced ? num(r.runs, 1) : '–', 'num')}${
        cell('sim.be.max', num(r.max, 0), 'num')}${cell('sim.be.verdict', verdictText(r))}</tr>`;
    });
    Html.set(el('simBe'), Html.t`<caption class="vh">${t('sim.be.cap')}</caption>${
      head(['sim.col.alt', 'sim.be.always', 'sim.be.perRun', 'sim.be.runs', 'sim.be.max', 'sim.be.verdict'],
        ['sim.be.always', 'sim.be.perRun', 'sim.be.runs', 'sim.be.max'])}<tbody>${body}</tbody>`);
  }

  function renderResults(vm) {
    el('simSummary').textContent = summary(vm);
    Html.set(el('simNotes'), notes(vm));
    resultsTable(vm);
    el('simBeIntro').textContent = t('sim.be.intro', {buy: buyLabel(vm.sim.buy)});
    breakEvenTable(vm);
  }

  return {mount: mount, render: renderResults, summary: summary, buyLabel: buyLabel};
})();
