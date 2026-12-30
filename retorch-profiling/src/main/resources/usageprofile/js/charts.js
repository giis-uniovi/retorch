/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Chart builders use shared lifecycle, styles, patterns and time-axis collaborators. */
const Charts = (() => {
  const engine = ChartEngine.create(echarts);
  const time = ChartTimeAxis.create(engine.get);
  /* Semantic table with the data of a chart, inside a keyboard-scrollable labelled region. rows: [[rowHeader, cell...]] */
  const dataTable = (id, caption, head, rows) => {
    const capId = `${id}Cap`;
    const th = head.map((h) => Html.t`<th scope="col">${h}</th>`);
    const tr = rows.map((r) => {
      const cells = r.slice(1).map((v) => Html.t`<td>${v}</td>`);
      return Html.t`<tr><th scope="row">${r[0]}</th>${cells}</tr>`;
    });
    Html.set(document.getElementById(id), Html.t`<div class="data-scroll" role="region" tabindex="0" aria-labelledby="${capId}"><table><caption id="${capId}" class="vh">${
      caption}</caption><thead><tr>${th}</tr></thead><tbody>${tr}</tbody></table></div>`);
  };

  /* entries: [{name, value, color, pattern}]; title names the chart for assistive technologies. */
  const pie = (id, entries, title) => {
    const f = ChartStyle.fonts(id);
    const total = entries.reduce((s, e) => s + e.value, 0);
    const parts = entries.map((e) => `${e.name} ${Fmt.num(total ? 100 * e.value / total : 0, 0)} %`).join(', ');
    return engine.mk(id, ChartOptions.pie(f, entries), `${title}. ${I18n.t('desc.pie', {parts})}`);
  };

  const stacked = (id, spec) => engine.mk(id, ChartOptions.stacked(ChartStyle.fonts(id), spec), spec.description);

  /* What the views use to draw: one facade over ChartEngine, ChartTimeAxis, ChartStyle and ChartPatterns, plus the two generic
     charts (pie, stacked bars) and the table with the data of a chart. */
  return {dataTable, pie, stacked, ...engine, ...time, ...ChartStyle, ...ChartPatterns};
})();
