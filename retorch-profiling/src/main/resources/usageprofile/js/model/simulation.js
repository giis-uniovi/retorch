/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Model: the projection simulator. How many times the suite runs per day, in which pattern and with which purchase option decide
   what every alternative costs per month. Pure functions (no DOM, no translations); every cost is USD and T is the duration in
   seconds of the measured execution. */
const Simulation = (() => {
  const HOURS_MONTH = 730;
  const DAY_HOURS = 24;
  const SECONDS_HOUR = 3600;
  const DEFAULTS = {runs: 4, days: 22, pattern: 'perRun', hours: 10, disc: 0, buy: 'od'};
  const LIMITS = {runs: [0.1, 1000], days: [1, 31], hours: [0.5, 24], disc: [0, 95]};
  const PATTERNS = ['perRun', 'always', 'hours'];
  const PAY_ORDER = {NO_UPFRONT: 0, ALL_UPFRONT: 1};
  const MAX_CURVES = 4;

  /* ---- formulas ---- */
  const storageRun = (alt) => alt.items.filter((i) => i.object === 'storage').reduce((s, i) => s + i.cost, 0);
  const computeRun = (alt, storage = storageRun(alt)) => Math.max(0, alt.total - storage);

  /* The disk exists all month (730 h) in the always-on patterns: its hourly rate is the measured storage cost over T. */
  const storageMonthly = (storage, T) => T > 0 ? storage / T * SECONDS_HOUR * HOURS_MONTH : 0;

  const perRunCost = (compute, storage, disc) => compute * (1 - disc / 100) + storage;

  const perRunMonthly = (compute, storage, runs, days, disc) => runs * days * perRunCost(compute, storage, disc);

  const onDemandMonthly = (hourly, disc, hoursOn, storage, T) => hourly * (1 - disc / 100) * hoursOn + storageMonthly(storage, T);

  const reservedMonthly = (effectiveHourly, storage, T) => effectiveHourly * HOURS_MONTH + storageMonthly(storage, T);

  const hoursOn = (pattern, hoursPerDay, days) => pattern === 'always' ? HOURS_MONTH : hoursPerDay * days;

  const availableHours = (pattern, hoursPerDay) => pattern === 'always' ? DAY_HOURS : hoursPerDay;

  /* Fraction of the available hours per day that the executions keep the VM busy (> 1: the suite does not fit). */
  const utilisation = (runs, T, available) => available > 0 ? runs * T / SECONDS_HOUR / available : Infinity;

  const maxRuns = (T, available) => T > 0 ? Math.floor(available * SECONDS_HOUR / T) : Infinity;

  /* Runs per day from which the always-on option is cheaper than paying every execution on demand. */
  const breakEven = (alwaysMonthly, days, perRun) => perRun > 0 && days > 0 ? alwaysMonthly / (days * perRun) : Infinity;

  const calc = {HOURS_MONTH, storageRun, computeRun, storageMonthly, perRunCost,
    perRunMonthly, onDemandMonthly, reservedMonthly, hoursOn,
    availableHours, utilisation, maxRuns, breakEven};

  /* ---- reservations ---- */
  const resKey = (r) => `${r.termYears}-${r.payment}`;
  const isVm = (a) => a.kind === 'VM';

  /* The purchase options the alternatives offer, sorted by term and payment: ['1-NO_UPFRONT', '1-ALL_UPFRONT', ...]. */
  const reservationKeys = (alternatives) => {
    const found = {};
    for (const a of alternatives) { for (const r of a.reservations ?? []) { found[resKey(r)] = r; } }
    return Object.keys(found).map((k) => found[k]).sort((a, b) => a.termYears - b.termYears || (PAY_ORDER[a.payment] || 0) - (PAY_ORDER[b.payment] || 0)).map(resKey);
  };

  const findReservation = (alt, key) => (alt.reservations || []).find((r) => resKey(r) === key) || null;

  /* ---- projection of one alternative ---- */
  /* p: {runs, days, pattern, hours, disc, buy}; res: the reservation of this alternative for p.buy, or null. */
  const project = (alt, T, p, res, storage = storageRun(alt)) => {
    const compute = computeRun(alt, storage);
    const unit = perRunCost(compute, storage, p.disc);
    const row = {alt, perRunCost: unit, res, util: null, fits: true, missing: false, mode: 'perRun',
      monthly: perRunMonthly(compute, storage, p.runs, p.days, p.disc)};
    if (!isVm(alt)) { row.mode = p.pattern === 'perRun' ? 'perRun' : 'perUse'; return row; }
    if (p.pattern === 'perRun') { return row; }
    row.util = utilisation(p.runs, T, availableHours(p.pattern, p.hours));
    row.fits = row.util <= 1;
    if (res) {
      row.mode = 'res';
      row.monthly = reservedMonthly(res.effectiveHourly, storage, T);
    } else {
      row.mode = p.pattern === 'always' ? 'od24' : 'odHours';
      row.missing = p.buy !== 'od';
      row.monthly = onDemandMonthly(alt.hourlyPrice, p.disc, hoursOn(p.pattern, p.hours, p.days), storage, T);
    }
    return row;
  };

  /* Projection of every alternative, cheapest per month first; best = the cheapest that fits (or the cheapest if none fits). */
  const compute = (alternatives, T, p, storage = new Map()) => {
    const rows = alternatives.map((a) => project(a, T, p, p.buy === 'od' ? null : findReservation(a, p.buy), storage.get(a)));
    rows.sort((a, b) => a.monthly - b.monthly);
    const fitting = rows.filter((r) => r.fits);
    return {rows, best: (fitting.length ? fitting : rows)[0] || null};
  };

  /* Always-on option (24x7) of a VM against the per-execution on-demand price. */
  const breakEvenRow = (alt, T, p, storage = storageRun(alt)) => {
    const res = p.buy === 'od' ? null : findReservation(alt, p.buy);
    const row = {alt, priced: p.buy === 'od' || !!res, max: maxRuns(T, DAY_HOURS),
      perRun: perRunCost(computeRun(alt, storage), storage, p.disc)};
    row.always = res ? reservedMonthly(res.effectiveHourly, storage, T)
      : onDemandMonthly(alt.hourlyPrice, p.disc, HOURS_MONTH, storage, T);
    row.runs = breakEven(row.always, p.days, row.perRun);
    row.verdict = p.runs >= row.runs ? 'yes' : 'not';
    if (row.runs > row.max) { row.verdict = 'never'; }
    return row;
  };

  /* Break-even rows of the VM alternatives, cheapest always-on first. */
  const breakEvenRows = (alternatives, T, p, storage = new Map()) => alternatives.filter(isVm)
    .map((a) => breakEvenRow(a, T, p, storage.get(a))).sort((a, b) => a.always - b.always);

  /* ---- chart: monthly cost against runs per day ---- */
  /* Last runs-per-day value of the x axis. */
  const runAxis = (p, cap) => {
    const top = Math.max(2, Math.min(100, cap));
    return Math.max(top, p.runs > top ? Math.min(1000, Math.ceil(p.runs * 1.2)) : top);
  };

  const range = (n) => Array.from({length: n}, (v, i) => i + 1);

  /* Lines of one projected alternative: [{kind: 'perRun'|'od'|'res', data: [[runs, usd]]}] (the od line also has `hours` in the
     'hours' pattern, so the view can name it). Always-on lines stop where the VM is full. */
  const curves = (row, p, xs, T, storage = storageRun(row.alt)) => {
    const flat = (value, cap) => xs.filter((x) => x <= cap).map((x) => [x, value]);
    const lines = [{kind: 'perRun', data: xs.map((x) => [x, x * p.days * row.perRunCost])}];
    if (!isVm(row.alt)) { return lines; }
    const hoursMode = p.pattern === 'hours';
    const on = hoursMode ? p.hours * p.days : HOURS_MONTH;
    const od = onDemandMonthly(row.alt.hourlyPrice, p.disc, on, storage, T);
    lines.push({kind: 'od', hours: hoursMode ? p.hours : null, data: flat(od, maxRuns(T, hoursMode ? p.hours : DAY_HOURS))});
    if (row.res) {
      lines.push({kind: 'res', data: flat(reservedMonthly(row.res.effectiveHourly, storage, T), maxRuns(T, DAY_HOURS))});
    }
    return lines;
  };

  /* Value inside the limits of its field, or the default when it is not a number. */
  const clamp = (key, value) => {
    const v = typeof value === 'number' ? value : Number.parseFloat(value);
    return Number.isFinite(v) ? Math.min(LIMITS[key][1], Math.max(LIMITS[key][0], v)) : DEFAULTS[key];
  };

  const inRange = (key, value) => {
    const v = typeof value === 'number' ? value : Number.parseFloat(value);
    return Number.isFinite(v) && v >= LIMITS[key][0] && v <= LIMITS[key][1];
  };

  return {HOURS_MONTH, DAY_HOURS, DEFAULTS, LIMITS, PATTERNS, MAX_CURVES,
    calc, project, compute, breakEvenRow, breakEvenRows, reservationKeys,
    findReservation, runAxis, range, curves, clamp, inRange, isVm};
})();
