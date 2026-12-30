/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const ChartStyle = (() => {
  /* ---- sizes: derived from the user's root font size and the container width (320 px .. 1280 px) ---- */
  const rootPx = () => Number.parseFloat(getComputedStyle(document.documentElement).fontSize) || 16;

  const fluid = (minRem, maxRem, width) => {
    const k = Math.min(1, Math.max(0, (width - 320) / 960));
    return (minRem + (maxRem - minRem) * k) * rootPx();
  };

  /* Pixel sizes for the texts and spacing of the chart that lives in the element `id`. */
  const fonts = (id) => {
    const w = document.getElementById(id).clientWidth || window.innerWidth;
    const root = rootPx();
    return {w, root, text: Math.round(fluid(0.75, 0.875, w)), tip: Math.round(fluid(0.8125, 0.9375, w)), narrow: w < 30 * root};
  };

  const axis = (f, extra) => {
    const c = Theme.colors();
    return {splitNumber: f.narrow ? 3 : 5,
      axisLine: {lineStyle: {color: c.line}}, axisLabel: {color: c.muted, fontSize: f.text, hideOverlap: true},
      splitLine: {lineStyle: {color: c.line}}, nameTextStyle: {color: c.muted, fontSize: f.text}, ...extra};
  };

  const legend = (f, extra) => ({textStyle: {color: Theme.colors().muted, fontSize: f.text}, type: 'scroll', itemWidth: f.root * 1.4,
      itemHeight: f.root * 0.9, itemGap: f.root * 0.75, pageIconColor: Theme.colors().muted, ...extra});

  return {fonts, axis, legend};
})();
