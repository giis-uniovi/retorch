/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const Accessibility = (() => {
  const el = (id) => document.getElementById(id);
  /* One polite live region for the messages that are not tied to a focus change. */
  const announce = (text) => {
    const live = el('live');
    live.textContent = '';
    window.requestAnimationFrame(() => { live.textContent = text; });
  };

  /* Selector of a re-creatable control (identified by an attribute inside a known container), or null. */
  const focusPath = (node) => {
    const root = node?.closest?.('#table,#cmpHelpers,#tabs,#cmpTabs,#providerBoxes,#graphPanel');
    const attr = ['id', 'data-select', 'data-helper', 'data-cmp', 'data-v', 'value'].find((a) => root && node.hasAttribute(a));
    if (!attr) { return null; }
    const value = node.getAttribute(attr).replace(/["\\]/g, String.raw`\$&`);
    return `#${root.id} [${attr}="${value}"]`;
  };

  /* Runs a render that re-creates controls and puts the keyboard focus back on the equivalent control. */
  const keepFocus = (action) => {
    const path = focusPath(document.activeElement);
    action();
    const again = path ? document.querySelector(path) : null;
    if (again && again !== document.activeElement) { again.focus({preventScroll: true}); }
  };

  return {announce, keepFocus};
})();
