/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Pieces shared by the views: small HTML builders and the idempotent control synchronisation. A view never reads the state: it
   receives a view-model, writes only inside its own root element and puts what the user did in data-act attributes, which the
   controller turns into changes of the state (controller.js). */
const View = (() => {
  const SELECTED = Html.raw(' selected');
  const CHECKED = Html.raw(' checked');

  /* The element with this id inside the root of a view. */
  const $ = (root, id) => root.querySelector(`#${id}`);

  const option = (value, text, current) => Html.t`<option value="${value}"${value === current ? SELECTED : ''}>${text}</option>`;

  /* Pressed-state buttons (tabs). items: [[value, i18n key]]; act: the action the controller runs. */
  const tabs = (act, current, items) => Html.join(items.map((t) => Html.t`<button type="button" data-act="${act}" data-v="${t[0]}" class="${current === t[0] ? 'on' : ''}" aria-pressed="${String(current === t[0])}">${I18n.t(t[1])}</button>`), ' ');

  const kpiCard = (name, value, hint) => {
    const extra = hint ? Html.t`<dd class="hint">${hint}</dd>` : '';
    return Html.t`<div class="card kpi"><dt>${name}</dt><dd>${value}</dd>${extra}</div>`;
  };

  /* Fills a <select> from [[value, text]]. The options are rebuilt only when they changed (another language), so a render never
     takes the keyboard focus away from a select the user is using; the selection is always synchronised. */
  const syncSelect = (select, options, current) => {
    const key = JSON.stringify(options);
    if (select.dataset.options !== key) {
      Html.set(select, options.map((o) => option(o[0], o[1], current)));
      select.dataset.options = key;
    }
    select.value = current;
  };

  /* Checks the radio with this value and moves the sliding indicator of the segmented control. */
  const syncSegment = (group, current) => {
    for (const [index, input] of group.querySelectorAll('input').entries()) {
      input.checked = input.value === current;
      if (input.checked) { group.style.setProperty('--i', index); }
    }
  };

  /* Data table of a stacked chart: one row per category, one column per stack. */
  const stackTable = (id, caption, headLabel, categories, stacks) => {
    Charts.dataTable(id, caption, [headLabel, ...stacks.map((s) => s.name)],
      categories.map((c, i) => [c, ...stacks.map((s) => Fmt.usd(s.values[i]))]));
  };

  /* Name, colour and fill pattern of a lifecycle phase. */
  const phaseStyle = (phase) => ({name: I18n.t(`phase.${phase}`), color: Theme.colors().phase[phase], pattern: Charts.PHASE_PATTERNS[phase]});

  /* The same for a cloud object; n is its position, which gives the pattern. */
  const objectStyle = (object, n) => ({name: I18n.t(`obj.${object}`), color: Theme.colors().object[object], pattern: Charts.cyclePattern(n * 3)});

  return {CHECKED, $, tabs, kpiCard, syncSelect, syncSegment,
    stackTable, phaseStyle, objectStyle};
})();
