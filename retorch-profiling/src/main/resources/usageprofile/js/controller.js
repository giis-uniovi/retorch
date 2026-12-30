/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Wires the page and coordinates state, navigation and partial renders. */
const Controller = (() => {
  let data = null;
  let profile = null;
  let store = null;
  let models = null;
  let actions = null;
  let navigation = null;
  let simulator = null;
  let lastSizeClass = '';
  const roots = {};

  const el = (id) => document.getElementById(id);
  const state = () => store.get();

  /* ---- rendering ---- */
  const RENDER = {
    header: () => { HeaderView.render(models.header()); },
    usage: () => { UsageView.render({timeline: data.timeline}); },
    graph: () => { if (data.graph) { GraphView.render(models.graph()); } },
    panel: () => { PanelView.render(models.panel()); },
    panelCost: () => { PanelView.renderCost(models.panel()); },
    panelChart: () => { PanelView.renderChart(models.panel()); },
    alternatives: () => { AlternativesView.render(models.alternatives()); },
    table: () => { TableView.render(models.table()); },
    compare: () => { CompareView.render(models.compare()); },
    detail: () => { DetailView.render(models.detail()); },
    sim: () => { simulator.render(); }
  };

  /* Renders the given units once, in page order (a unit that the full render of its view already covers is skipped). */
  const renderUnits = (units) => {
    for (const unit of units) { RENDER[unit](); }
  };

  const sizeClass = () => {
    const f = Charts.fonts('usage');
    return [f.root, f.text, f.tip, f.narrow].join('|');
  };

  /* ---- changes of the state ---- */
  /* Keep the last selection while filters hide all alternatives. */
  const keepSelectionVisible = () => {
    const alts = models.visibleAlternatives();
    if (alts.length && !alts.some((a) => a.id === state().selectedAlt)) { return store.update({selectedAlt: alts[0].id}); }
    return [];
  };

  /* The language and the theme chosen by the user are remembered; the ones a link gives are applied only. */
  const applyPreferences = (changed, remember) => {
    if (changed.includes('lang')) { I18n.set(state().lang, remember); I18n.apply(); }
    if (changed.includes('theme')) { Theme.set(state().theme, remember); }
  };

  /* After a change: preferences, the hash, the views that depend on it (but not the units in skip). Returns the changed keys. */
  const commit = (changed, remember, skip) => {
    const all = [...changed, ...keepSelectionVisible()];
    if (!all.length) { return all; }
    applyPreferences(all, remember);
    navigation.write();
    Accessibility.keepFocus(() => {
      renderUnits(RenderPlan.plan(all, skip));
    });
    return all;
  };

  /* options: announce ('alt' | 'node' | 'cmp': what to tell assistive technologies), focus ('panel' | 'item': where the focus goes
     after a TJob change), skip (units not to render: the control the user just used already shows the change). */
  const act = (patch, options) => {
    const o = options ?? {};
    const previousNode = state().node;
    const changed = commit(store.update(patch), true, o.skip);
    if (o.announce === 'alt') {
      const alt = profile.find(state().selectedAlt);
      if (alt) { Accessibility.announce(`${profile.label(alt)}: ${Fmt.usd(alt.total)}`); }
    } else if (o.announce === 'node') {
      const node = profile.node(state().node);
      Accessibility.announce(node ? I18n.t('graph.selected', {id: node.id, n: node.tests.length}) : I18n.t('graph.closed'));
      if (node && o.focus === 'panel') { PanelView.focusHeading(); }
      if (!node && previousNode && o.focus === 'item') { GraphView.focusItem(previousNode); }
    } else if (o.announce === 'cmp') {
      Accessibility.announce(I18n.t('cmp.selected', {n: state().compared.length}));
    }
    return changed;
  };

  /* ---- events ---- */
  /* The widths and the root font size change what the charts need: the charts adapt to the size at once and are drawn again only when
     the text sizes they use changed (a root font size or breakpoint change). */
  const bindResize = () => {
    let timer = null;
    lastSizeClass = sizeClass();
    const later = () => {
      window.clearTimeout(timer);
      timer = window.setTimeout(() => {
        Charts.resizeAll();
        const now = sizeClass();
        if (now !== lastSizeClass) {
          lastSizeClass = now;
          Accessibility.keepFocus(() => { renderUnits(RenderPlan.charts); });
        }
      }, 150);
    };
    window.addEventListener('resize', later);
  };

  /* The link the user navigated to: what it does not say is the default, the user's language and theme stay. The id of an element
     (the skip link) is not a link of the dashboard: the browser has already moved there, so only the address is written again. */
  const onHashChange = () => {
    if (el(window.location.hash.slice(1))) { navigation.write(); return; }
    const pending = simulator.cancel();
    const patch = navigation.read({lang: state().lang, theme: state().theme});
    const changed = commit(store.update(patch), false);
    if (pending && !RenderPlan.plan(changed).includes('sim')) { simulator.render(); }
  };

  const bind = () => {
    for (const id of ['top', 'altCard', 'tableCard', 'cmpCard', 'detail', 'graphCard']) {
      for (const type of ['click', 'change']) { roots[id].addEventListener(type, actions.onEvent); }
    }
    simulator.bind(el('simForm'));
    document.addEventListener('keydown', (e) => {
      const inside = roots.graphCard.contains(document.activeElement) || document.activeElement === document.body;
      if (e.key === 'Escape' && state().node && inside) { act({node: null}, {announce: 'node', focus: 'item'}); }
    });
    bindResize();
    window.addEventListener('hashchange', onHashChange);
  };

  /* ---- start ---- */
  const mount = () => {
    for (const id of ['top', 'summary', 'graphCard', 'graphPanel', 'altCard', 'tableCard', 'cmpCard', 'detail', 'simCard']) { roots[id] = el(id); }
    HeaderView.mount(roots.top, roots.summary);
    GraphView.mount(roots.graphCard);
    PanelView.mount(roots.graphPanel);
    AlternativesView.mount(roots.altCard);
    TableView.mount(roots.tableCard);
    CompareView.mount(roots.cmpCard);
    DetailView.mount(roots.detail);
    SimulatorView.mount(roots.simCard);
  };

  /* data: the JSON of the page. Order: the link is read, the page is rendered once, then the events are bound. */
  const start = (pageData) => {
    data = pageData;
    profile = Profile.create(data);
    I18n.init();
    Theme.init(() => { Accessibility.keepFocus(() => { renderUnits(RenderPlan.everything); }); });
    const context = {
      langs: I18n.LANGS, themes: Theme.MODES, altIds: data.alternatives.map((a) => a.id),
      nodeIds: profile.nodes().map((n) => n.id), providers: profile.providers(), kinds: profile.kinds(), regions: profile.regions(),
      cheapestIds: profile.cheapest().map((a) => a.id), buyKeys: Simulation.reservationKeys(data.alternatives),
      lang: I18n.lang(), defaultLang: I18n.detect()
    };
    store = State.create(context);
    models = ViewModels.create({data, profile, context, state, act, simulation: Simulation});
    simulator = SimulatorEdits.create({
      view: SimulatorView, model: models.sim, announce: Accessibility.announce,
      save: (params) => { act({sim: params}); }
    }, window);
    navigation = Navigation.create({state, context});
    actions = ControllerActions.create({state, act, context});
    mount();
    const link = navigation.read({lang: I18n.lang(), theme: Theme.mode()});
    store.update(link);
    keepSelectionVisible();
    applyPreferences(['lang', 'theme'], false);
    Charts.setTimeSpan(Math.max(data.timeline.t.length ? data.timeline.t.at(-1) : 0, profile.span()));
    renderUnits(RenderPlan.everything);
    bind();
  };

  return {start};
})();
