/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Keep pending form input intact across resizes and preference changes. */
const SimulatorEdits = (() => {
  const INPUT_DELAY = 120;
  const ANNOUNCE_DELAY = 900;

  const create = (deps, timers) => {
    let editTimer = null;
    let announceTimer = null;
    let lastAnnounced = '';
    let lastModel = null;
    let needsRender = false;

    const render = () => {
      needsRender = editTimer !== null;
      if (needsRender) { return; }
      lastModel = deps.model();
      deps.view.render(lastModel);
    };

    /* The errors are shown and read, with the result, once the user stops typing. */
    const settle = () => {
      const text = [...deps.view.check(), deps.view.summary(lastModel)].filter(Boolean).join(' ');
      if (text && text !== lastAnnounced) {
        lastAnnounced = text;
        deps.announce(text);
      }
    };

    const save = () => {
      editTimer = null;
      deps.save(deps.view.read());
      // An unchanged value does not trigger a render through the state.
      if (needsRender) { render(); }
      announceTimer = timers.setTimeout(settle, ANNOUNCE_DELAY);
    };

    const onInput = () => {
      timers.clearTimeout(announceTimer);
      timers.clearTimeout(editTimer);
      editTimer = timers.setTimeout(save, INPUT_DELAY);
    };

    /* The user left a field or chose an option. */
    const onChange = () => {
      deps.view.check();
      onInput();
    };

    const cancel = () => {
      const pending = editTimer !== null;
      timers.clearTimeout(editTimer);
      timers.clearTimeout(announceTimer);
      editTimer = null;
      needsRender = false;
      return pending;
    };

    const bind = (form) => {
      form.addEventListener('input', onInput);
      form.addEventListener('change', onChange);
      form.addEventListener('submit', (e) => { e.preventDefault(); });
    };

    return {bind, render, cancel};
  };

  return {create};
})();
