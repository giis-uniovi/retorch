/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const ExecutionGraph = (function () {
  const MIN_NO_DATA = 0.03;
  const isNum = function (v) { return typeof v === 'number'; };
  function byStageThenStart(nodes) {
    return nodes.slice().sort(function (a, b) {
      return a.stage - b.stage || (isNum(a.startSec) ? a.startSec : 1e12) - (isNum(b.startSec) ? b.startSec : 1e12) ||
        (a.id < b.id ? -1 : 1);
    });
  }

  /* A TJob has measurements when its start and at least one phase duration are numbers. */
  function measured(n) {
    return isNum(n.startSec) && (isNum(n.setupSec) || isNum(n.execSec) || isNum(n.teardownSec));
  }

  /* Rows of the Gantt chart: start, segment lengths and end of every TJob, in stage order so predecessors are resolved first.
     A TJob without data is a placeholder that starts when its predecessors end. */
  function ganttLayout(nodes) {
    const rows = byStageThenStart(nodes);
    const byId = {};
    rows.forEach(function (n, i) {
      const ok = measured(n);
      const r = {node: n, row: i, noData: !ok, start: ok ? n.startSec : 0, setup: n.setupSec || 0, exec: n.execSec || 0, tear: n.teardownSec || 0};
      r.duration = duration(n);
      r.end = r.start + r.setup + r.exec + r.tear;
      byId[n.id] = r;
    });
    const longest = Math.max.apply(null, rows.map(function (n) { return byId[n.id].end; }).concat([1]));
    rows.forEach(function (n) {
      const r = byId[n.id];
      if (!r.noData) { return; }
      const ends = n.predecessors.map(function (p) { return byId[p] ? byId[p].end : 0; });
      r.start = Math.max.apply(null, ends.concat([0]));
      r.end = r.start + longest * MIN_NO_DATA;
    });
    // the time axis must also hold the placeholders, which may end after the last measured TJob
    const span = Math.max.apply(null, rows.map(function (n) { return byId[n.id].end; }).concat([longest]));
    return {rows: rows.map(function (n) { return byId[n.id]; }), byId: byId, longest: longest, span: span};
  }

  /* Sum of the measured phase durations of a TJob, or null when it has none. */
  function duration(n) {
    const parts = [n.setupSec, n.execSec, n.teardownSec].filter(isNum);
    return parts.length ? parts.reduce(function (s, v) { return s + v; }, 0) : null;
  }

  return {measured: measured, ganttLayout: ganttLayout, duration: duration};
})();
