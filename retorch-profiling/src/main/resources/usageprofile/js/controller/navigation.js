/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const Navigation = (() => {
  const create = (deps) => {
    const {context} = deps;
    const write = () => {
      const text = Hash.serialize(deps.state(), context);
      const url = text ? `#${text}` : window.location.pathname + window.location.search;
      try { window.history.replaceState(null, '', url); } catch { /* Some local pages forbid replaceState. */ }
    };

    const read = (preferences) => State.resolve(Hash.parse(window.location.hash, context), context, preferences);
    return {write, read};
  };
  return {create};
})();
