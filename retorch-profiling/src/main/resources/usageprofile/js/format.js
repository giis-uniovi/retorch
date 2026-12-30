/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Locale-aware formatting helpers. */
const Fmt = (() => {
  const lang = () => I18n.lang();

  const num = (v, digits) => Number(v).toLocaleString(lang(), {minimumFractionDigits: digits, maximumFractionDigits: digits});

  const usd = (v) => {
    let decimals = 5;
    if (v >= 1) { decimals = 2; } else if (v >= 0.01) { decimals = 3; }
    return `$${num(v, decimals)}`;
  };

  const pct = (v) => `${num(v, 0)} %`;

  const dur = (s) => `${num(s, 0)} ${I18n.t('unit.s')}`;

  const date = (ms) => ms ? new Date(ms).toLocaleString(lang()) : I18n.t('app.unknownDate');

  /* Number with unit, or a dash when there is no measurement. */
  const orDash = (v, formatter) => v === null || v === undefined ? '–' : formatter(v);


  return {
    num, usd, pct, dur, date, orDash
  };
})();
