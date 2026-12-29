/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Chart builders use shared lifecycle, styles, patterns and time-axis collaborators. */
const Charts = (function () {
  const engine = ChartEngine.create(echarts);
  const time = ChartTimeAxis.create(engine.get);
  /* Semantic table with the data of a chart, inside a keyboard-scrollable labelled region. rows: [[rowHeader, cell...]] */
  function dataTable(id, caption, head, rows) {
    const capId = id + 'Cap';
    const th = head.map(function (h) { return Html.t`<th scope="col">${h}</th>`; });
    const tr = rows.map(function (r) {
      return Html.t`<tr><th scope="row">${r[0]}</th>${r.slice(1).map(function (v) { return Html.t`<td>${v}</td>`; })}</tr>`;
    });
    Html.set(document.getElementById(id), Html.t`<div class="data-scroll" role="region" tabindex="0" aria-labelledby="${capId}"><table><caption id="${capId}" class="vh">${
      caption}</caption><thead><tr>${th}</tr></thead><tbody>${tr}</tbody></table></div>`);
  }

  /* entries: [{name, value, color, pattern}]; title names the chart for assistive technologies. */
  function pie(id, entries, title) {
    const f = ChartStyle.fonts(id);
    const total = entries.reduce(function (s, e) { return s + e.value; }, 0);
    const parts = entries.map(function (e) { return e.name + ' ' + Fmt.num(total ? 100 * e.value / total : 0, 0) + ' %'; }).join(', ');
    return engine.mk(id, ChartOptions.pie(f, entries), title + '. ' + I18n.t('desc.pie', {parts: parts}));
  }

  function stacked(id, spec) {
    return engine.mk(id, ChartOptions.stacked(ChartStyle.fonts(id), spec), spec.description);
  }

  /* What the views use to draw: one facade over ChartEngine, ChartTimeAxis, ChartStyle and ChartPatterns, plus the two generic
     charts (pie, stacked bars) and the table with the data of a chart. */
  return Object.assign({dataTable: dataTable, pie: pie, stacked: stacked}, engine, time, ChartStyle, ChartPatterns);
})();
