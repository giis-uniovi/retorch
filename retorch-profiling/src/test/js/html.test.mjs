/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import test from 'node:test';
import assert from 'node:assert/strict';
import {load} from './helpers/load.mjs';

const {Html} = load(['html.js'], ['Html']);
const hostile = `<"'&>`;
const escaped = '&lt;&quot;&#39;&amp;&gt;';

test('a template escapes every value and only inserts as they are the fragments made by Html', () => {
  assert.equal(String(Html.t`<p title="${hostile}">${hostile}</p>`), `<p title="${escaped}">${escaped}</p>`);
  assert.equal(String(Html.t`<i>${Html.raw('<b>ok</b>')}${Html.t`<b>${'<'}</b>`}${'<b>no</b>'}</i>`), '<i><b>ok</b><b>&lt;</b>&lt;b&gt;no&lt;/b&gt;</i>');
  assert.equal(String(Html.t`<ul>${['a', '<'].map((v) => Html.t`<li>${v}</li>`)}</ul>`), '<ul><li>a</li><li>&lt;</li></ul>');
  assert.equal(String(Html.t`[${null}${undefined}${false}${0}]`), '[0]');
});

test('fragments are joined and written inside an element', () => {
  const links = [Html.t`<a>${'1'}</a>`, Html.t`<a>${'<'}</a>`];
  assert.equal(String(Html.join(links, ' ')), '<a>1</a> <a>&lt;</a>');
  assert.equal(String(Html.join(links)), '<a>1</a><a>&lt;</a>');
  assert.equal(Html.set({}, links).innerHTML, '<a>1</a><a>&lt;</a>');
});
