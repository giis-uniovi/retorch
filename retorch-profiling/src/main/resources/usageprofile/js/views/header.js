/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* View: the header (SUT and branch, subtitle, language and theme selectors) and the summary under it (warnings and key figures).
   vm: {lang, theme, plan, pricesFetchedAt, sut: {name, url, branch}, warnings: [text], kpis: {durationSec, peakCpu, peakMemGb, peakDiskGb,
   alternatives}}. */
const HeaderView = (() => {
  let head = null;
  let summary = null;

  const mount = (headRoot, summaryRoot) => {
    head = headRoot;
    summary = summaryRoot;
  };

  /* SUT name linked to its repository (only an https address is ever linked) and branch, when the execution knows them. */
  const renderFacts = (sut) => {
    const facts = [];
    if (sut.name) {
      const link = URL.canParse(sut.url) && new URL(sut.url).protocol === 'https:'
        ? Html.t`<a href="${sut.url}" target="_blank" rel="noopener noreferrer">${sut.name}<span class="vh"> ${I18n.t('head.newTab')}</span></a>`
        : sut.name;
      facts.push(Html.t`<span class="fact"><span class="fact-k">${I18n.t('head.sut')}</span> ${link}</span>`);
    }
    if (sut.branch) { facts.push(Html.t`<span class="fact"><span class="fact-k">${I18n.t('head.branch')}</span> <code>${sut.branch}</code></span>`); }
    const box = View.$(head, 'facts');
    Html.set(box, facts);
    box.hidden = !facts.length;
  };

  /* The logo of the application under test (the SUT name is its alt text), if the page has one; the slot is hidden otherwise. */
  const renderAppLogo = (sut) => {
    const slot = View.$(head, 'appLogo');
    Html.set(slot, Icons.appImg(sut.name || I18n.t('head.appLogo')));
    slot.hidden = !Icons.hasApp();
  };

  const render = (vm) => {
    renderAppLogo(vm.sut);
    View.syncSegment(View.$(head, 'langGroup'), vm.lang);
    View.syncSegment(View.$(head, 'themeGroup'), vm.theme);
    renderFacts(vm.sut);
    View.$(head, 'sub').textContent = I18n.t('app.subtitle', {plan: vm.plan, date: Fmt.date(vm.pricesFetchedAt)});
    document.title = [vm.sut.name, vm.plan, I18n.t('app.title')].filter(Boolean).join(' · '); // the tab shows the start: what tells one profile from another
    // the generator writes the warnings in English whatever the language of the page
    Html.set(View.$(summary, 'warnings'), vm.warnings.map((w) => Html.t`<div class="warn" lang="en">${w}</div>`));
    const k = vm.kpis;
    const cards = [['kpi.duration', Fmt.dur(k.durationSec)], ['kpi.peakCpu', `${Fmt.num(k.peakCpu, 2)} vCPU`], ['kpi.peakMem', `${Fmt.num(k.peakMemGb, 2)} GB`],
      ['kpi.peakDisk', `${Fmt.num(k.peakDiskGb, 2)} GB`, I18n.t('kpi.peakDiskHint')], ['kpi.alternatives', k.alternatives]];
    Html.set(View.$(summary, 'kpis'), cards.map((c) => View.kpiCard(I18n.t(c[0]), c[1], c[2])));
  };

  return {mount, render};
})();
