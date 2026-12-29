/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* View: the table of all the alternatives (shown by the filters, in the chosen order) with the checkbox that adds each one to the
   comparison and the selection shortcuts. Wide: a table with sticky header. Narrow (container query in the CSS): one card per
   alternative, built from data-label.
   vm: {rows: [{id, label, provider, kind (their icons), region, total, used, over, picked: selected alternative, compared: ticked}]}. */
const TableView = (() => {
  const cell = (key, text) => {
    const label = I18n.t(`table.${key}`);
    return Html.t`<td data-label="${label}">${text}</td>`;
  };

  let root = null;

  const mount = (rootEl) => { root = rootEl; };

  const render = (vm) => {
    const cols = ['table.alt', 'table.type', 'table.region', 'table.total', 'table.used', 'table.over'];
    const headers = cols.map((c) => Html.t`<th scope="col">${I18n.t(c)}</th>`);
    const head = Html.t`<caption id="tableCaption" class="vh">${I18n.t('table.title')}</caption><thead><tr><th scope="col"><span class="vh">${I18n.t('cmp.pick')}</span></th>${headers}</tr></thead>`;
    const rows = vm.rows.map((r) => {
      const pickLabel = `${I18n.t('cmp.pick')} ${r.label}`;
      const kindName = I18n.t(`kind.${r.kind}`);
      const kind = Html.t`${Icons.kindImg(r.kind)}${kindName}`;
      return Html.t`<tr class="alt ${r.picked ? 'sel' : ''}" data-id="${r.id}"><td class="c-pick"><label class="cell-check"><input type="checkbox" data-act="pick" data-cmp="${r.id}" aria-label="${pickLabel}"${
        r.compared ? View.CHECKED : ''}></label></td><th scope="row"><button type="button" class="link" data-act="select-alt" data-select="${r.id}"${
        r.picked ? Html.raw(' aria-current="true"') : ''}>${Icons.both(r.provider, r.kind)}${r.label}</button></th>${cell('type', kind)}${cell('region', r.region)}${
        cell('total', Fmt.usd(r.total))}${cell('used', Fmt.usd(r.used))}${cell('over', Fmt.usd(r.over))}</tr>`;
    });
    Html.set(View.$(root, 'table'), Html.t`${head}<tbody>${rows}</tbody>`);
    Html.set(View.$(root, 'cmpHelpers'), Html.join([['all', 'cmp.all'], ['none', 'cmp.none'], ['cheapest', 'cmp.cheapest']].map((h) => Html.t`<button type="button" data-act="helper" data-helper="${h[0]}">${I18n.t(h[1])}</button>`), ' '));
  };

  return {mount, render};
})();
