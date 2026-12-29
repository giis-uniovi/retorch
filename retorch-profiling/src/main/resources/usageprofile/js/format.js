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

  const dur = (s) => {
    if (s >= 3600) { return `${num(s / 3600, 1)} ${I18n.t('unit.h')}`; }
    if (s >= 60) { return `${num(s / 60, 1)} ${I18n.t('unit.min')}`; }
    return `${num(s, 0)} ${I18n.t('unit.s')}`;
  };

  const date = (ms) => ms ? new Date(ms).toLocaleString(lang()) : I18n.t('app.unknownDate');

  /* Number with unit, or a dash when there is no measurement. */
  const orDash = (v, formatter) => v === null || v === undefined ? '–' : formatter(v);


  return {
    num, usd, pct, dur, date, orDash
  };
})();
