/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const Navigation = (function () {
  function create(deps) {
    const context = deps.context;
    function write() {
      const text = Hash.serialize(deps.state(), context);
      const url = text ? '#' + text : window.location.pathname + window.location.search;
      try { window.history.replaceState(null, '', url); } catch (e) { /* Some local pages forbid replaceState. */ }
    }

    function read(preferences) {
      return State.resolve(Hash.parse(window.location.hash, context), context, preferences);
    }
    return {write: write, read: read};
  }
  return {create: create};
})();
