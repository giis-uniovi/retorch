/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Keep pending form input intact across resizes and preference changes. */
const SimulatorEdits = (function () {
  const INPUT_DELAY = 120;
  const ANNOUNCE_DELAY = 900;

  function create(deps, timers) {
    let editTimer = null;
    let announceTimer = null;
    let lastAnnounced = '';
    let lastModel = null;
    let needsRender = false;

    function render() {
      needsRender = editTimer !== null;
      if (needsRender) { return; }
      lastModel = deps.model();
      deps.view.render(lastModel);
    }

    function announce() {
      const text = deps.view.summary(lastModel);
      if (text && text !== lastAnnounced) {
        lastAnnounced = text;
        deps.announce(text);
      }
    }

    function save() {
      editTimer = null;
      deps.save(deps.view.read());
      // An unchanged value does not trigger a render through the state.
      if (needsRender) { render(); }
      announceTimer = timers.setTimeout(announce, ANNOUNCE_DELAY);
    }

    function onInput() {
      timers.clearTimeout(announceTimer);
      timers.clearTimeout(editTimer);
      editTimer = timers.setTimeout(save, INPUT_DELAY);
    }

    function cancel() {
      const pending = editTimer !== null;
      timers.clearTimeout(editTimer);
      timers.clearTimeout(announceTimer);
      editTimer = null;
      needsRender = false;
      return pending;
    }

    function bind(form) {
      form.addEventListener('input', onInput);
      form.addEventListener('change', onInput);
      form.addEventListener('submit', function (e) { e.preventDefault(); });
    }

    return {bind: bind, render: render, cancel: cancel};
  }

  return {create: create};
})();
