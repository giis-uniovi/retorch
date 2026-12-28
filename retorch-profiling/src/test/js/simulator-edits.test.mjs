/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {load} from './helpers/load.mjs';

const {SimulatorEdits} = load(['controller/simulator-edits.js'], ['SimulatorEdits']);

function fixture() {
  const handlers = {}, pending = new Map(), renders = [], announcements = [];
  let input = 4, saved = 4;
  const timers = {
    setTimeout(fn, delay) { pending.set(fn, delay); return fn; },
    clearTimeout(fn) { pending.delete(fn); }
  };
  const editor = SimulatorEdits.create({
    model: () => saved,
    view: {read: () => input, render: value => { renders.push(value); input = value; }, summary: String},
    save(value) { if (saved !== value) { saved = value; editor.render(); } },
    announce: text => announcements.push(text)
  }, timers);
  editor.bind({addEventListener: (event, handler) => { handlers[event] = handler; }});
  editor.render();
  return {editor, renders, announcements, pending,
    type(value) { input = value; handlers.input(); },
    tick(delay) {
      for (const [fn, ms] of [...pending]) {
        if (ms === delay) { pending.delete(fn); fn(); }
      }
    }};
}

test('a preference change during input redraws once with the edited value', () => {
  const f = fixture();
  f.type(9);
  f.editor.render();
  assert.deepEqual(f.renders, [4]);
  f.tick(120);
  assert.deepEqual(f.renders, [4, 9]);
});

test('a deferred resize redraws even when the effective value stays the same', () => {
  const f = fixture();
  f.type(4);
  f.editor.render();
  f.editor.render();
  f.tick(120);
  assert.deepEqual(f.renders, [4, 4]);
});

test('new input immediately cancels stale announcements and navigation cancels pending edits', () => {
  const f = fixture();
  f.type(8);
  f.tick(120);
  f.type(9);
  f.tick(900);
  assert.deepEqual(f.announcements, []);
  f.tick(120);
  f.tick(900);
  assert.deepEqual(f.announcements, ['9']);
  f.type(10);
  assert.equal(f.editor.cancel(), true);
  assert.equal(f.pending.size, 0);
  assert.deepEqual(f.renders, [4, 8, 9]);
});
