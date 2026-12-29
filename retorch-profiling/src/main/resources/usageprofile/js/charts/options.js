/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Build reusable chart options independently of the ECharts instance and its container. */
const ChartOptions = (() => {
  const {axis} = ChartStyle, {legend} = ChartStyle;
  const {ARIA_DECAL} = ChartPatterns, {decal} = ChartPatterns;

  const pie = (f, entries) => ({
      aria: ARIA_DECAL,
      tooltip: {trigger: 'item', formatter: (p) => Html.str(Html.t`${p.name}: ${Fmt.usd(p.value)} (${Fmt.num(p.percent, 1)}%)`)},
      legend: legend(f, {bottom: 0, type: 'plain'}),
      series: [{type: 'pie', radius: ['38%', '64%'], center: ['50%', '40%'], label: {show: false},
        itemStyle: {borderColor: Theme.colors().card, borderWidth: 1},
        data: entries.map((e) => ({name: e.name, value: e.value, itemStyle: {color: e.color, decal: decal(e.pattern)}}))}]
    });

  /* Width of the names of a horizontal bar chart: they wrap inside it, none is cut. */
  const nameWidth = (f) => Math.min(f.w * 0.45, f.root * 22);

  /* The name in lines that fit the width, broken at spaces (a longer word is split). ECharts cannot wrap a label with icons itself.
     0.55 em is the mean width of a character, 4 the characters that the icons take. */
  const wrap = (f, name) => {
    const size = Math.max(8, Math.floor(nameWidth(f) / (f.text * 0.55)) - 4);
    const lines = [];
    for (const word of name.split(' ').flatMap((w) => w.match(new RegExp(`.{1,${size}}`, 'g')) ?? [])) {
      const line = lines.length ? `${lines.at(-1)} ${word}` : word;
      if (lines.length && line.length <= size) { lines[lines.length - 1] = line; } else { lines.push(word); }
    }
    return lines.join('\n');
  };

  /* Height of a horizontal bar chart: every row is as tall as the longest wrapped name needs, at least `row` root ems. */
  const barsHeight = (f, names, row, min) => {
    const lines = Math.max(1, ...names.map((n) => wrap(f, n).split('\n').length));
    return Math.max(f.root * min, names.length * Math.max(f.root * row, (lines + 0.5) * f.text * 1.3) + f.root * 6);
  };

  /* The labels of the category axis: with the icons of the providers, and wrapped when the bars are horizontal. */
  const categoryLabel = (f, spec) => {
    const icons = spec.providers ? Icons.rich(spec.providers, spec.kinds) : null;
    const label = {color: Theme.colors().muted, fontSize: f.text, width: nameWidth(f), ...icons};
    if (!spec.horizontal) { return {...label, overflow: 'truncate', hideOverlap: true}; }
    const formatter = (value, index) => (icons ? icons.formatter(wrap(f, value), index) : wrap(f, value));
    return {...label, formatter, lineHeight: f.text * 1.3, interval: 0};
  };

  /* Stacked bars. spec: {categories:[label], providers, kinds:[provider and kind of every category, optional: give the icons], stacks:[{name,color,pattern,values[]}], horizontal, description, axisName (default USD), format (default Fmt.usd)} */
  const stacked = (f, spec) => {
    const valueAxis = axis(f, {type: 'value', name: spec.axisName || 'USD', nameLocation: spec.horizontal ? 'middle' : 'end', nameGap: f.root * 1.8});
    const categoryAxis = axis(f, {type: 'category', data: spec.categories, splitLine: {show: false}, inverse: !!spec.horizontal,
      axisLabel: categoryLabel(f, spec)});
    return {
      aria: ARIA_DECAL,
      tooltip: {trigger: 'axis', axisPointer: {type: 'shadow'}, valueFormatter: spec.format || Fmt.usd}, legend: legend(f, {top: 0}),
      grid: {left: 10, right: f.root * 1.25, top: f.root * (spec.horizontal ? 2.4 : 3.4), bottom: f.root * (spec.horizontal ? 2.2 : 0.6), containLabel: true},
      xAxis: spec.horizontal ? valueAxis : categoryAxis,
      yAxis: spec.horizontal ? categoryAxis : valueAxis,
      series: spec.stacks.map((s) => ({name: s.name, type: 'bar', stack: spec.grouped ? undefined : 'cost', color: s.color, itemStyle: {decal: decal(s.pattern), borderColor: Theme.colors().card, borderWidth: 1}, data: s.values}))
    };
  };

  return {pie, stacked, barsHeight};
})();
