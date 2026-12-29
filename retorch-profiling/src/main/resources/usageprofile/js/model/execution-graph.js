/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const ExecutionGraph = (() => {
  const MIN_NO_DATA = 0.03;
  const isNum = (v) => typeof v === 'number';
  const byStageThenStart = (nodes) => [...nodes].sort((a, b) => a.stage - b.stage || (isNum(a.startSec) ? a.startSec : 1e12) - (isNum(b.startSec) ? b.startSec : 1e12) ||
        (a.id < b.id ? -1 : 1));

  /* A TJob has measurements when its start and at least one phase duration are numbers. */
  const measured = (n) => isNum(n.startSec) && (isNum(n.setupSec) || isNum(n.execSec) || isNum(n.teardownSec));

  /* Rows of the Gantt chart: start, segment lengths and end of every TJob, in stage order so predecessors are resolved first.
     A TJob without data is a placeholder that starts when its predecessors end. */
  const ganttLayout = (nodes) => {
    const rows = byStageThenStart(nodes);
    const byId = {};
    for (const [i, n] of rows.entries()) {
      const ok = measured(n);
      const r = {node: n, row: i, noData: !ok, start: ok ? n.startSec : 0, setup: n.setupSec || 0, exec: n.execSec || 0, tear: n.teardownSec || 0};
      r.duration = duration(n);
      r.end = r.start + r.setup + r.exec + r.tear;
      byId[n.id] = r;
    }
    const longest = Math.max(...rows.map((n) => byId[n.id].end), 1);
    for (const n of rows) {
      const r = byId[n.id];
      if (!r.noData) { continue; }
      const ends = n.predecessors.map((p) => byId[p] ? byId[p].end : 0);
      r.start = Math.max(...ends, 0);
      r.end = r.start + longest * MIN_NO_DATA;
    }
    // the time axis must also hold the placeholders, which may end after the last measured TJob
    const span = Math.max(...rows.map((n) => byId[n.id].end), longest);
    return {rows: rows.map((n) => byId[n.id]), byId, longest, span};
  };

  /* Sum of the measured phase durations of a TJob, or null when it has none. */
  const duration = (n) => {
    const parts = [n.setupSec, n.execSec, n.teardownSec].filter(isNum);
    return parts.length ? parts.reduce((s, v) => s + v, 0) : null;
  };

  return {measured, ganttLayout, duration};
})();
