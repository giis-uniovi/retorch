/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const SimulatorForm = (() => {
  const digits = (v) => v % 1 ? 1 : 0;

  const FIELDS = {runs: 'simRuns', days: 'simDays', hours: 'simHours', disc: 'simDisc'};
  const {LIMITS} = Simulation;
  const {DEFAULTS} = Simulation;
  const t = (key, params) => I18n.t(key, params);
  let root = null;
  const el = (id) => View.$(root, id);
  const mount = (rootEl) => { root = rootEl; };
  /* ---- the form ---- */
  const rangeText = (key) => ({min: Fmt.num(LIMITS[key][0], digits(LIMITS[key][0])), max: Fmt.num(LIMITS[key][1], digits(LIMITS[key][1]))});

  /* Marks a field out of range (aria-invalid and its message, which the input always names in aria-describedby) and says whether it is
     marked. Without report a new error waits, because the user may be typing, but a corrected one goes away at once. */
  const mark = (key, report) => {
    const input = el(FIELDS[key]);
    const err = el(`${FIELDS[key]}Err`);
    const wrong = !Simulation.inRange(key, input.value) && (report || !err.hidden);
    input.setAttribute('aria-invalid', String(wrong));
    err.hidden = !wrong;
    err.textContent = wrong ? t('sim.err', rangeText(key)) : '';
    return wrong;
  };

  /* The user stopped typing or left a field: marks every field shown that is out of range and returns their messages. */
  const check = () => Object.keys(FIELDS)
    .filter((key) => (key !== 'hours' || !el('simHoursField').hidden) && mark(key, true))
    .map((key) => [t(`sim.${key}`), t('sim.err', rangeText(key))].join(': '));

  const readNumber = (key) => {
    mark(key, false);
    return Simulation.clamp(key, el(FIELDS[key]).value);
  };

  /* What the form says: {runs, days, hours, disc, pattern, buy}, every number inside its limits. */
  const read = () => {
    const checked = root.querySelector('input[name="simPattern"]:checked');
    const pattern = checked ? checked.value : DEFAULTS.pattern;
    el('simHoursField').hidden = pattern !== 'hours';
    return {runs: readNumber('runs'), days: readNumber('days'), hours: readNumber('hours'), disc: readNumber('disc'),
      pattern, buy: el('simBuy').value || 'od'};
  };

  /* Puts the state into the form: a number is written only when it differs from what the input says once clamped, so the text of an
     input the user left out of range (and its error) is kept. The purchase options are rebuilt only when their texts change. */
  const syncForm = (vm) => {
    for (const key of Object.keys(FIELDS)) {
      const input = el(FIELDS[key]);
      if (Simulation.clamp(key, input.value) !== vm.sim[key]) { input.value = String(vm.sim[key]); }
    }
    const radio = root.querySelector(`input[name="simPattern"][value="${vm.sim.pattern}"]`);
    if (radio) { radio.checked = true; }
    View.syncSelect(el('simBuy'), vm.buyKeys.map((k) => [k, SimulatorResults.buyLabel(k)]), vm.sim.buy);
    read(); // translates the errors and shows the hours field when it applies
  };

  return {mount, read, check, sync: syncForm};
})();
