/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const SimulatorChart = (() => {
  const LINE_STYLES = {perRun: 'solid', od: 'dashed', res: 'dotted'};
  /* The shape of the alternative, so that the lines are not told apart by colour only; one point in every SYMBOL_EVERY shows it. */
  const SYMBOLS = ['circle', 'rect', 'triangle', 'diamond', 'pin'];
  const SYMBOL_EVERY = 12;
  const t = (key, params) => I18n.t(key, params);
  /* Label of the cost axis: whole dollars from 10, so that the labels stay short. */
  const axisUsd = (v) => {
    if (v >= 10) { return `$${Fmt.num(v, 0)}`; }
    return v === 0 ? '$0' : Fmt.usd(v);
  };

  /* ---- chart: monthly cost vs runs per day ---- */
  const lineName = (line) => {
    if (line.kind === 'perRun') { return t('sim.line.perRun'); }
    if (line.kind === 'res') { return t('sim.line.res'); }
    return line.hours !== null ? t('sim.line.odHours', {h: Fmt.num(line.hours, 1)}) : t('sim.line.od24');
  };

  const markLine = (p, f) => {
    const c = Theme.colors();
    return {silent: true, symbol: 'none', lineStyle: {color: c.fg, width: 1.5, type: 'solid'},
      label: {formatter: t('sim.chart.now', {n: Fmt.num(p.runs, 1)}), color: c.fg, fontSize: f.text, position: 'insideEndTop'}, data: [{xAxis: p.runs}]};
  };

  const chartSeries = (vm, f) => {
    const series = [];
    for (const [n, entry] of vm.chart.series.entries()) {
      for (const line of entry.lines) {
        const s = {name: `${vm.labelOf(entry.row.alt)} · ${lineName(line)}`, type: 'line', showAllSymbol: true, symbol: SYMBOLS[n % SYMBOLS.length],
          symbolSize: (value, params) => params.dataIndex % SYMBOL_EVERY === (n * 2) % SYMBOL_EVERY ? f.root * 0.6 : 0, data: line.data, color: Theme.cycleColor(n),
          lineStyle: {width: 2, type: LINE_STYLES[line.kind]}};
        if (!series.length) { s.markLine = markLine(vm.sim, f); }
        series.push(s);
      }
    }
    return series;
  };

  const renderChart = (vm) => {
    const p = vm.sim;
    const {xs} = vm.chart;
    const f = Charts.fonts('simChart');
    const c = Theme.colors();
    Charts.setHeight('simChart', f.root * (f.narrow ? 24 : 22));
    Charts.mk('simChart', {
      tooltip: {trigger: 'axis', axisPointer: {type: 'line', snap: true}, valueFormatter: Fmt.usd}, legend: Charts.legend(f, {top: 0}),
      grid: {left: 10, right: f.root * 1.25, top: f.root * 3.4, bottom: f.root * 3, containLabel: true},
      xAxis: Charts.axis(f, {type: 'value', min: Math.min(1, p.runs), max: xs.at(-1), name: t('sim.chart.x'), nameLocation: 'middle',
        nameGap: f.root * 1.8, splitLine: {show: false}, axisLabel: {color: c.muted, fontSize: f.text, hideOverlap: true}}),
      yAxis: Charts.axis(f, {type: 'value', name: t('sim.chart.y'), nameGap: f.root * 0.6, nameTextStyle: {color: c.muted, fontSize: f.text, align: 'left'},
        axisLabel: {color: c.muted, fontSize: f.text, formatter: axisUsd}}),
      series: chartSeries(vm, f)
    }, `${t('sim.chart.title')}. ${t('desc.sim', {n: vm.chart.series.length, runs: Fmt.num(p.runs, 1)})}`);
  };

  return {render: renderChart};
})();
