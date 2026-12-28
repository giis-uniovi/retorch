/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Wires the page and coordinates state, navigation and partial renders. */
const Controller = (function () {
  const SOURCE = {ui: 'ui', hash: 'hash', start: 'start'};

  let data = null;
  let profile = null;
  let store = null;
  let models = null;
  let actions = null;
  let navigation = null;
  let simulator = null;
  let lastSizeClass = '';
  const roots = {};

  const el = function (id) { return document.getElementById(id); };
  const state = function () { return store.get(); };

  /* ---- rendering ---- */
  const RENDER = {
    header: function () { HeaderView.render(models.header()); },
    usage: function () { UsageView.render({timeline: data.timeline}); },
    graph: function () { if (data.graph) { GraphView.render(models.graph()); } },
    panel: function () { PanelView.render(models.panel()); },
    panelCost: function () { PanelView.renderCost(models.panel()); },
    panelChart: function () { PanelView.renderChart(models.panel()); },
    alternatives: function () { AlternativesView.render(models.alternatives()); },
    table: function () { TableView.render(models.table()); },
    compare: function () { CompareView.render(models.compare()); },
    detail: function () { DetailView.render(models.detail()); },
    sim: function () { simulator.render(); }
  };

  /* Renders the given units once, in page order (a unit that the full render of its view already covers is skipped). */
  function renderUnits(units) {
    units.forEach(function (unit) { RENDER[unit](); });
  }

  function sizeClass() {
    const f = Charts.fonts('usage');
    return [f.root, f.text, f.tip, f.narrow].join('|');
  }

  /* ---- changes of the state ---- */
  /* Keep the last selection while filters hide all alternatives. */
  function keepSelectionVisible() {
    const alts = models.visibleAlternatives();
    if (alts.length && !alts.some(function (a) { return a.id === state().selectedAlt; })) { return store.update({selectedAlt: alts[0].id}); }
    return [];
  }

  /* The language and the theme chosen by the user are remembered; the ones a link gives are applied only. */
  function applyPreferences(changed, source) {
    if (changed.indexOf('lang') >= 0) { I18n.set(state().lang, source === SOURCE.ui); I18n.apply(); }
    if (changed.indexOf('theme') >= 0) { Theme.set(state().theme, source === SOURCE.ui, true); }
  }

  /* After a change: preferences, the hash, the views that depend on it (but not the units in skip). Returns the changed keys. */
  function commit(changed, source, skip) {
    const all = changed.concat(keepSelectionVisible());
    if (!all.length) { return all; }
    applyPreferences(all, source);
    navigation.write();
    Accessibility.keepFocus(function () {
      renderUnits(RenderPlan.plan(all, skip));
    });
    return all;
  }

  /* options: announce ('alt' | 'node' | 'cmp': what to tell assistive technologies), focus ('panel' | 'item': where the focus goes
     after a TJob change), skip (units not to render: the control the user just used already shows the change), source. */
  function act(patch, options) {
    const o = options || {};
    const previousNode = state().node;
    const changed = commit(store.update(patch), o.source || SOURCE.ui, o.skip);
    if (o.announce === 'alt') {
      const alt = profile.find(state().selectedAlt);
      if (alt) { Accessibility.announce(profile.label(alt) + ': ' + Fmt.usd(alt.total)); }
    } else if (o.announce === 'node') {
      const node = profile.node(state().node);
      Accessibility.announce(node ? I18n.t('graph.selected', {id: node.id, n: node.tests.length}) : I18n.t('graph.closed'));
      if (node && o.focus === 'panel') { PanelView.focusHeading(); }
      if (!node && previousNode && o.focus === 'item') { GraphView.focusItem(previousNode); }
    } else if (o.announce === 'cmp') {
      Accessibility.announce(I18n.t('cmp.selected', {n: state().compared.length}));
    }
    return changed;
  }

  /* ---- events ---- */
  /* The widths and the root font size change what the charts need: the charts adapt to the size at once and are drawn again only when
     the text sizes they use changed (a root font size or breakpoint change). */
  function bindResize() {
    let timer = null;
    lastSizeClass = sizeClass();
    const later = function () {
      window.clearTimeout(timer);
      timer = window.setTimeout(function () {
        Charts.resizeAll();
        const now = sizeClass();
        if (now !== lastSizeClass) {
          lastSizeClass = now;
          Accessibility.keepFocus(function () { renderUnits(RenderPlan.charts); });
        }
      }, 150);
    };
    window.addEventListener('resize', later);
    window.addEventListener('orientationchange', later);
  }

  /* The link the user navigated to: what it does not say is the default, the user's language and theme stay. */
  function onHashChange() {
    const pending = simulator.cancel();
    const patch = navigation.read({lang: state().lang, theme: state().theme});
    const changed = commit(store.update(patch), SOURCE.hash);
    if (pending && RenderPlan.plan(changed).indexOf('sim') < 0) { simulator.render(); }
  }

  function bind() {
    ['top', 'altCard', 'tableCard', 'cmpCard', 'detail', 'graphCard'].forEach(function (id) {
      ['click', 'change'].forEach(function (type) { roots[id].addEventListener(type, actions.onEvent); });
    });
    simulator.bind(el('simForm'));
    document.addEventListener('keydown', function (e) {
      const inside = roots.graphCard.contains(document.activeElement) || document.activeElement === document.body;
      if (e.key === 'Escape' && state().node && inside) { act({node: null}, {announce: 'node', focus: 'item'}); }
    });
    bindResize();
    window.addEventListener('hashchange', onHashChange);
  }

  /* ---- start ---- */
  function mount() {
    ['top', 'summary', 'usageCard', 'graphCard', 'graphPanel', 'altCard', 'tableCard', 'cmpCard', 'detail', 'simCard'].forEach(function (id) { roots[id] = el(id); });
    HeaderView.mount(roots.top, roots.summary);
    UsageView.mount(roots.usageCard);
    GraphView.mount(roots.graphCard);
    PanelView.mount(roots.graphPanel);
    AlternativesView.mount(roots.altCard);
    TableView.mount(roots.tableCard);
    CompareView.mount(roots.cmpCard);
    DetailView.mount(roots.detail);
    SimulatorView.mount(roots.simCard);
  }

  /* data: the JSON of the page. Order: the link is read, the page is rendered once, then the events are bound. */
  function start(pageData) {
    data = pageData;
    profile = Profile.create(data);
    I18n.init();
    Theme.init(function () { renderUnits(RenderPlan.everything); });
    const context = {
      langs: I18n.LANGS, themes: Theme.MODES, altIds: data.alternatives.map(function (a) { return a.id; }),
      nodeIds: profile.nodes().map(function (n) { return n.id; }), providers: profile.providers(), kinds: profile.kinds(), regions: profile.regions(),
      cheapestIds: profile.cheapest().map(function (a) { return a.id; }), buyKeys: Simulation.reservationKeys(data.alternatives),
      lang: I18n.lang(), defaultLang: I18n.detect()
    };
    store = State.create(context);
    models = ViewModels.create({data: data, profile: profile, context: context, state: state, act: act, simulation: Simulation});
    simulator = SimulatorEdits.create({
      view: SimulatorView, model: models.sim, announce: Accessibility.announce,
      save: function (params) { act({sim: params}); }
    }, window);
    navigation = Navigation.create({state: state, context: context});
    actions = ControllerActions.create({state: state, act: act, context: context});
    mount();
    const link = navigation.read({lang: I18n.lang(), theme: Theme.mode()});
    store.update(link);
    keepSelectionVisible();
    applyPreferences(['lang', 'theme'], SOURCE.start);
    Charts.setTimeSpan(Math.max(data.timeline.t.length ? data.timeline.t[data.timeline.t.length - 1] : 0, profile.span()));
    renderUnits(RenderPlan.everything);
    bind();
  }

  return {start: start};
})();
