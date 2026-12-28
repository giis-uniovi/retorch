/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const ControllerActions = (function () {
  function create(deps) {
    const state = deps.state, act = deps.act, context = deps.context;
    const without = function (list, value) { return list.filter(function (x) { return x !== value; }); };

    /* data-act -> what to do. on: the event that triggers it ('click' for buttons, 'change' for controls with a value). */
    const ACTIONS = {
      'lang': {on: 'change', run: function (t) { if (t.checked) { act({lang: t.value}); } }},
      'theme': {on: 'change', run: function (t) { if (t.checked) { act({theme: t.value}); } }},
      'provider': {on: 'change', run: function (t) {
        const off = without(state().filters.offProviders, t.value);
        act({filters: {offProviders: t.checked ? off : off.concat([t.value])}});
      }},
      'kind': {on: 'change', run: function (t) { act({filters: {kind: t.value}}); }},
      'region': {on: 'change', run: function (t) { act({filters: {region: t.value}}); }},
      'over': {on: 'change', run: function (t) { act({showOver: t.checked}); }},
      'metric': {on: 'change', run: function (t) { act({metric: t.value}); }},
      'sort': {on: 'change', run: function (t) { act({sort: t.value}); }},
      'cmp-group': {on: 'click', run: function (t) { act({cmpGroup: t.getAttribute('data-v')}); }},
      'group': {on: 'click', run: function (t) { act({group: t.getAttribute('data-v')}); }},
      'select-alt': {on: 'click', run: function (t) { act({selectedAlt: t.getAttribute('data-select')}, {announce: 'alt'}); }},
      'pick': {on: 'change', run: function (t) {
        const id = t.getAttribute('data-cmp');
        const others = without(state().compared, id);
        act({compared: t.checked ? others.concat([id]) : others}, {announce: 'cmp', skip: ['table']});
      }},
      'helper': {on: 'click', run: function (t) {
        const ids = {all: context.altIds, none: [], cheapest: context.cheapestIds}[t.getAttribute('data-helper')] || [];
        act({compared: ids}, {announce: 'cmp'});
      }},
      'select-node': {on: 'click', run: function (t) { act({node: t.getAttribute('data-node')}, {announce: 'node', focus: 'panel'}); }},
      'close-panel': {on: 'click', run: function () { act({node: null}, {announce: 'node', focus: 'item'}); }},
      'cont-metric': {on: 'change', run: function (t) { act({contMetric: t.value}); }}
    };

    /* One delegated listener per root and event type: the target (or its closest ancestor) with a data-act runs its action. */
    function onEvent(e) {
      const target = e.target.closest ? e.target.closest('[data-act]') : null;
      const action = target ? ACTIONS[target.getAttribute('data-act')] : null;
      if (action && action.on === e.type) { action.run(target); return; }
      // a click on the row of an alternative (not on its checkbox or label) selects it
      const row = e.type === 'click' && e.target.closest ? e.target.closest('tr.alt') : null;
      if (row && !e.target.closest('input,label,button')) { act({selectedAlt: row.getAttribute('data-id')}, {announce: 'alt'}); }
    }

    return {onEvent: onEvent};
  }
  return {create: create};
})();
