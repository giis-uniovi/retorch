/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Build reusable chart options independently of the ECharts instance and its container. */
const ChartOptions = (function () {
  const axis = ChartStyle.axis, legend = ChartStyle.legend;
  const ARIA_DECAL = ChartPatterns.ARIA_DECAL, decal = ChartPatterns.decal;

  function pie(f, entries) {
    return {
      aria: ARIA_DECAL,
      tooltip: {trigger: 'item', formatter: function (p) { return Html.str(Html.t`${p.name}: ${Fmt.usd(p.value)} (${Fmt.num(p.percent, 1)}%)`); }},
      legend: legend(f, {bottom: 0, type: 'plain'}),
      series: [{type: 'pie', radius: ['38%', '64%'], center: ['50%', '40%'], label: {show: false},
        itemStyle: {borderColor: Theme.colors().card, borderWidth: 1},
        data: entries.map(function (e) { return {name: e.name, value: e.value, itemStyle: {color: e.color, decal: decal(e.pattern)}}; })}]
    };
  }

  /* Stacked bars. spec: {categories:[label], providers, kinds:[provider and kind of every category, optional: give the icons], stacks:[{name,color,pattern,values[]}], horizontal, description, axisName (default USD), format (default Fmt.usd)} */
  function stacked(f, spec) {
    const valueAxis = axis(f, {type: 'value', name: spec.axisName || 'USD', nameLocation: spec.horizontal ? 'middle' : 'end', nameGap: f.root * 1.8});
    const categoryAxis = axis(f, {type: 'category', data: spec.categories, splitLine: {show: false}, inverse: !!spec.horizontal,
      axisLabel: Object.assign({color: Theme.colors().muted, fontSize: f.text, width: Math.min(f.w * 0.45, f.root * 22), overflow: 'truncate', hideOverlap: !spec.horizontal},
        spec.providers ? Icons.rich(spec.providers, spec.kinds) : {})});
    return {
      aria: ARIA_DECAL,
      tooltip: {trigger: 'axis', axisPointer: {type: 'shadow'}, valueFormatter: spec.format || Fmt.usd}, legend: legend(f, {top: 0}),
      grid: {left: 10, right: f.root * 1.25, top: f.root * (spec.horizontal ? 2.4 : 3.4), bottom: f.root * (spec.horizontal ? 2.2 : 0.6), containLabel: true},
      xAxis: spec.horizontal ? valueAxis : categoryAxis,
      yAxis: spec.horizontal ? categoryAxis : valueAxis,
      series: spec.stacks.map(function (s) {
        return {name: s.name, type: 'bar', stack: spec.grouped ? undefined : 'cost', color: s.color, itemStyle: {decal: decal(s.pattern)}, data: s.values};
      })
    };
  }

  return {pie: pie, stacked: stacked};
})();
