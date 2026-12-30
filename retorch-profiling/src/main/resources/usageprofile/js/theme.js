/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Light / dark / auto theme. The effective theme is always written to html[data-theme]; CSS variables do the rest, charts included:
   Theme.colors() reads the text colours and the chart palettes (--phase-*, --object-*, --series-*, --cycle-*) from the CSS custom
   properties in effect, so a theme can adjust them. */
const Theme = (() => {
  const MODES = ['auto', 'light', 'dark'];
  const STORE_KEY = 'retorch.theme';
  const media = window.matchMedia ? window.matchMedia('(prefers-color-scheme: dark)') : null;
  /* The keys of the chart palettes: a CSS custom property --<palette>-<key> each. */
  const PALETTES = {
    phase: ['COI-setup', 'tjob-setup', 'tjob-testexec', 'tjob-teardown', 'coi-teardown', 'oversubscription'],
    object: ['compute', 'storage', 'browser'],
    series: ['used', 'over', 'cpu', 'mem', 'disk']
  };
  const CYCLE_SIZE = 10;
  let mode = 'auto';
  let onChange = () => {};
  let cache = null; // the colours of the theme in effect; dropped when the theme changes

  const effective = () => {
    if (mode === 'auto') { return media?.matches ? 'dark' : 'light'; }
    return mode;
  };

  const applyToPage = () => {
    cache = null;
    document.documentElement.dataset.theme = effective();
  };

  /* remember: store the choice. The change callback is not called: the caller renders. */
  const set = (newMode, remember) => {
    mode = MODES.includes(newMode) ? newMode : 'auto';
    if (remember) { try { window.localStorage.setItem(STORE_KEY, mode); } catch { /* storage unavailable */ } }
    applyToPage();
  };

  /* The colours in effect, for ECharts options: {fg, muted, line, card, accent, phase: {phase: colour}, object: {...}, series: {...},
     cycle: [colour]}. */
  const colors = () => {
    if (cache) { return cache; }
    const style = getComputedStyle(document.documentElement);
    const read = (name) => style.getPropertyValue(name).trim();
    const palette = (name) => {
      const out = {};
      for (const key of PALETTES[name]) { out[key] = read(`--${name}-${key}`); }
      return out;
    };
    const cycle = Array.from({length: CYCLE_SIZE}, (_, i) => read(`--cycle-${i}`));
    cache = {fg: read('--fg'), muted: read('--muted'), line: read('--line'), card: read('--card'), accent: read('--accent'),
      phase: palette('phase'), object: palette('object'), series: palette('series'), cycle};
    return cache;
  };

  /* Colour of the n-th item of a categorical series (TJobs, containers, simulator lines): the --cycle-* palette of the theme. */
  const cycleColor = (index) => {
    const {cycle} = colors();
    return cycle[index % cycle.length];
  };

  const init = (callback) => {
    onChange = callback;
    let saved = null;
    try { saved = window.localStorage.getItem(STORE_KEY); } catch { /* storage unavailable */ }
    mode = MODES.includes(saved) ? saved : 'auto';
    applyToPage();
    media?.addEventListener('change', () => { if (mode === 'auto') { applyToPage(); onChange(); } });
    window.matchMedia?.('(prefers-contrast: more)').addEventListener('change', () => { applyToPage(); onChange(); });
  };

  return {MODES, init, set, mode: () => mode, effective, colors, cycleColor};
})();
