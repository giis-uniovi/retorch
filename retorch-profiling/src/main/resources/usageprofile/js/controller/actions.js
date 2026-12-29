/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const ControllerActions = (() => {
  const without = (list, value) => list.filter((x) => x !== value);

  const create = (deps) => {
    const {state} = deps, {act} = deps, {context} = deps;

    /* data-act -> what to do. on: the event that triggers it ('click' for buttons, 'change' for controls with a value). */
    const ACTIONS = {
      'lang': {on: 'change', run: (t) => { if (t.checked) { act({lang: t.value}); } }},
      'theme': {on: 'change', run: (t) => { if (t.checked) { act({theme: t.value}); } }},
      'provider': {on: 'change', run: (t) => {
        const off = without(state().filters.offProviders, t.value);
        act({filters: {offProviders: t.checked ? off : [...off, t.value]}});
      }},
      'kind': {on: 'change', run: (t) => { act({filters: {kind: t.value}}); }},
      'region': {on: 'change', run: (t) => { act({filters: {region: t.value}}); }},
      'over': {on: 'change', run: (t) => { act({showOver: t.checked}); }},
      'metric': {on: 'change', run: (t) => { act({metric: t.value}); }},
      'sort': {on: 'change', run: (t) => { act({sort: t.value}); }},
      'cmp-group': {on: 'click', run: (t) => { act({cmpGroup: t.dataset.v}); }},
      'group': {on: 'click', run: (t) => { act({group: t.dataset.v}); }},
      'select-alt': {on: 'click', run: (t) => { act({selectedAlt: t.dataset.select}, {announce: 'alt'}); }},
      'pick': {on: 'change', run: (t) => {
        const id = t.dataset.cmp;
        const others = without(state().compared, id);
        act({compared: t.checked ? [...others, id] : others}, {announce: 'cmp', skip: ['table']});
      }},
      'helper': {on: 'click', run: (t) => {
        const ids = {all: context.altIds, none: [], cheapest: context.cheapestIds}[t.dataset.helper] || [];
        act({compared: ids}, {announce: 'cmp'});
      }},
      'select-node': {on: 'click', run: (t) => { act({node: t.dataset.node}, {announce: 'node', focus: 'panel'}); }},
      'close-panel': {on: 'click', run: () => { act({node: null}, {announce: 'node', focus: 'item'}); }},
      'cont-metric': {on: 'change', run: (t) => { act({contMetric: t.value}); }}
    };

    /* One delegated listener per root and event type: the target (or its closest ancestor) with a data-act runs its action. */
    const onEvent = (e) => {
      const target = e.target.closest ? e.target.closest('[data-act]') : null;
      const action = target ? ACTIONS[target.dataset.act] : null;
      if (action && action.on === e.type) { action.run(target); return; }
      // a click on the row of an alternative (not on its checkbox or label) selects it
      const row = e.type === 'click' && e.target.closest ? e.target.closest('tr.alt') : null;
      if (row && !e.target.closest('input,label,button')) { act({selectedAlt: row.dataset.id}, {announce: 'alt'}); }
    };

    return {onEvent};
  };
  return {create};
})();
