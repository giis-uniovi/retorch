/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const SimulatorForm = (function () {
  const FIELDS = {runs: 'simRuns', days: 'simDays', hours: 'simHours', disc: 'simDisc'};
  const LIMITS = Simulation.LIMITS;
  const DEFAULTS = Simulation.DEFAULTS;
  const t = function (key, params) { return I18n.t(key, params); };
  let root = null;
  const el = function (id) { return View.$(root, id); };
  function mount(rootEl) { root = rootEl; }
  /* ---- the form ---- */
  function rangeText(key) {
    const digits = function (v) { return v % 1 ? 1 : 0; };
    return {min: Fmt.num(LIMITS[key][0], digits(LIMITS[key][0])), max: Fmt.num(LIMITS[key][1], digits(LIMITS[key][1]))};
  }

  /* Marks the field invalid (aria-invalid + message linked by aria-describedby) and returns the value clamped to its range. */
  function readNumber(key) {
    const input = el(FIELDS[key]);
    const err = el(FIELDS[key] + 'Err');
    const raw = parseFloat(input.value);
    const ok = isFinite(raw) && raw >= LIMITS[key][0] && raw <= LIMITS[key][1];
    input.setAttribute('aria-invalid', String(!ok));
    err.hidden = ok;
    err.textContent = ok ? '' : t('sim.err', rangeText(key));
    if (ok) { input.removeAttribute('aria-describedby'); } else { input.setAttribute('aria-describedby', err.id); }
    return Simulation.clamp(key, raw);
  }

  /* What the form says: {runs, days, hours, disc, pattern, buy}, every number inside its limits. */
  function read() {
    const checked = root.querySelector('input[name="simPattern"]:checked');
    const pattern = checked ? checked.value : DEFAULTS.pattern;
    el('simHoursField').hidden = pattern !== 'hours';
    return {runs: readNumber('runs'), days: readNumber('days'), hours: readNumber('hours'), disc: readNumber('disc'),
      pattern: pattern, buy: el('simBuy').value || 'od'};
  }

  /* Puts the state into the form: a number is written only when it differs from what the input says once clamped, so the text of an
     input the user left out of range (and its error) is kept. The purchase options are rebuilt only when their texts change. */
  function syncForm(vm) {
    Object.keys(FIELDS).forEach(function (key) {
      const input = el(FIELDS[key]);
      if (Simulation.clamp(key, input.value) !== vm.sim[key]) { input.value = String(vm.sim[key]); }
    });
    const radio = root.querySelector('input[name="simPattern"][value="' + vm.sim.pattern + '"]');
    if (radio) { radio.checked = true; }
    View.syncSelect(el('simBuy'), vm.buyKeys.map(function (k) { return [k, SimulatorResults.buyLabel(k)]; }), vm.sim.buy);
    read(); // marks the fields (and translates the errors) and shows the hours field when it applies
  }

  return {mount: mount, read: read, sync: syncForm};
})();
