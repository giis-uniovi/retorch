/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const ChartPatterns = (() => {
  const ARIA_DECAL = {enabled: true, label: {enabled: false}, decal: {show: true}};
  const DECAL_COLOR = 'rgba(0,0,0,0.38)';
  const PATTERN_CYCLE = ['solid', 'stripes', 'dots', 'backStripes', 'horizontal', 'vertical'];
  /* Second, non-colour cue for every phase: a fill pattern (see decal / pattern). The colours are in the CSS (Theme.colors()). */
  const PHASE_PATTERNS = {
    'COI-setup': 'dots', 'tjob-setup': 'stripes', 'tjob-testexec': 'solid',
    'tjob-teardown': 'backStripes', 'coi-teardown': 'horizontal', 'oversubscription': 'vertical'
  };
  /* ---- non-colour cues: the same pattern as ECharts decal (legend, bars) and as canvas pattern (custom Gantt bars) ---- */
  const decal = (kind) => {
    const stripes = {symbol: 'rect', symbolSize: 1, dashArrayX: [1, 0], dashArrayY: [2, 5], color: DECAL_COLOR};
    const table = {
      solid: {symbol: 'none'},
      stripes: {rotation: Math.PI / 4, ...stripes},
      backStripes: {rotation: -Math.PI / 4, ...stripes},
      horizontal: {rotation: 0, ...stripes},
      vertical: {rotation: Math.PI / 2, ...stripes},
      dots: {symbol: 'circle', symbolSize: 1, dashArrayX: [[8, 8], [0, 8, 8, 0]], dashArrayY: [6, 0], color: DECAL_COLOR}
    };
    return table[kind] || table.solid;
  };

  const cyclePattern = (index) => PATTERN_CYCLE[index % PATTERN_CYCLE.length];

  const patternCache = {};

  const strokeLines = (ctx, lines) => {
    for (const l of lines) { ctx.moveTo(l[0], l[1]); ctx.lineTo(l[2], l[3]); }
  };

  const paintPattern = (ctx, kind, size) => {
    const lines = {
      stripes: [[0, size, size, 0], [-1, 1, 1, -1], [size - 1, size + 1, size + 1, size - 1]],
      backStripes: [[0, 0, size, size], [-1, size - 1, 1, size + 1], [size - 1, -1, size + 1, 1]],
      horizontal: [[0, size / 2, size, size / 2]],
      vertical: [[size / 2, 0, size / 2, size]]
    };
    ctx.beginPath();
    if (kind === 'dots') { ctx.arc(size / 2, size / 2, 1.5, 0, 2 * Math.PI); ctx.fill(); return; }
    strokeLines(ctx, lines[kind] || []);
    ctx.stroke();
  };

  /* Fill for zrender shapes: the colour with the pattern drawn over it (a plain colour for 'solid'). */
  const pattern = (kind, color) => {
    if (kind === 'solid' || !kind) { return color; }
    const key = kind + color;
    if (patternCache[key]) { return patternCache[key]; }
    const size = 8;
    const dpr = window.devicePixelRatio || 1;
    const canvas = document.createElement('canvas');
    canvas.width = canvas.height = size * dpr;
    const ctx = canvas.getContext('2d');
    ctx.scale(dpr, dpr);
    ctx.fillStyle = color;
    ctx.fillRect(0, 0, size, size);
    ctx.strokeStyle = DECAL_COLOR;
    ctx.fillStyle = DECAL_COLOR;
    ctx.lineWidth = 1.6;
    paintPattern(ctx, kind, size);
    patternCache[key] = {image: canvas, repeat: 'repeat', scaleX: 1 / dpr, scaleY: 1 / dpr};
    return patternCache[key];
  };

  return {ARIA_DECAL, PHASE_PATTERNS, decal, pattern, cyclePattern};
})();
