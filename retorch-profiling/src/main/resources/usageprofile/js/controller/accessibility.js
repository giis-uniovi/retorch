/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const Accessibility = (function () {
  const el = function (id) { return document.getElementById(id); };
  /* One polite live region for the messages that are not tied to a focus change. */
  function announce(text) {
    const live = el('live');
    live.textContent = '';
    window.requestAnimationFrame(function () { live.textContent = text; });
  }

  /* Selector of a re-creatable control (identified by a data attribute inside a known container), or null. */
  function focusPath(node) {
    const root = node && node.closest ? node.closest('#table,#cmpHelpers,#tabs,#cmpTabs') : null;
    const attr = ['data-select', 'data-helper', 'data-cmp', 'data-v'].find(function (a) { return root && node.hasAttribute(a); });
    return attr ? '#' + root.id + ' [' + attr + '="' + node.getAttribute(attr).replace(/["\\]/g, '\\$&') + '"]' : null;
  }

  /* Runs a render that re-creates controls and puts the keyboard focus back on the equivalent control. */
  function keepFocus(action) {
    const path = focusPath(document.activeElement);
    action();
    const again = path ? document.querySelector(path) : null;
    if (again) { again.focus({preventScroll: true}); }
  }

  return {announce: announce, keepFocus: keepFocus};
})();
