const test = require('node:test');
const assert = require('node:assert/strict');
const model = require('../app/src/main/assets/model.js');
const start = 1700000000000;

test('feeding clamps values and an invalid action does not create an interaction', () => {
  const state = model.create(start);
  for (let i = 0; i < 10; i++) model.interact(state, 'feed', start);
  assert.equal(state.hunger, 100); assert.equal(state.mood, 100);
  model.interact(state, 'invalid', start); assert.equal(state.interactions, 10);
  assert.equal(state.journal.length, 10);
});
test('transient actions return to idle while sleep persists and recovers energy', () => {
  const state = model.create(start);
  model.interact(state, 'touch', start); model.tick(state, start + 5000); assert.equal(state.action, 'idle');
  state.energy = 40; model.interact(state, 'sleep', start + 5000);
  model.tick(state, start + 120000); assert.equal(state.action, 'sleep'); assert.equal(state.energy, 46);
  model.interact(state, 'wake', start + 120000); assert.equal(state.action, 'idle');
});
test('focus survives a serialized reload and rewards completion exactly once', () => {
  let state = model.create(start); model.focus(state, 'start', 25, start);
  state = JSON.parse(JSON.stringify(state));
  assert.equal(model.snapshot(state, start + 10 * 60000).focusRemaining, 15 * 60000);
  model.tick(state, start + 30 * 60000); model.tick(state, start + 31 * 60000);
  assert.equal(state.focusSeconds, 25 * 60); assert.equal(state.focusRemaining, 0);
  assert.equal(state.journal.filter(e => e.title === '完成了一段专注').length, 1);
});
test('pause, resume and cancel count active time without counting the pause', () => {
  const state = model.create(start); model.focus(state, 'start', 15, start);
  model.focus(state, 'pause', 15, start + 2 * 60000);
  assert.equal(state.focusRemaining, 13 * 60000); assert.equal(state.focusSeconds, 120);
  model.tick(state, start + 20 * 60000); assert.equal(state.focusRemaining, 13 * 60000);
  model.focus(state, 'resume', 15, start + 20 * 60000);
  model.focus(state, 'cancel', 15, start + 23 * 60000);
  assert.equal(state.focusSeconds, 300); assert.equal(state.focusRemaining, 0); assert.equal(state.focusDeadline, 0);
});
test('starting an active focus does not reset its deadline or create duplicate history', () => {
  const state = model.create(start); model.focus(state, 'start', 45, start);
  const deadline = state.focusDeadline;
  model.focus(state, 'start', 15, start + 60000);
  assert.equal(state.focusDeadline, deadline); assert.equal(state.focusDuration, 45 * 60000); assert.equal(state.journal.length, 1);
});
test('long absences have bounded decay; inactive overlay adds no companion time', () => {
  const state = model.create(start); model.tick(state, start + 10 * 86400000);
  assert.equal(state.hunger, 18); assert.equal(state.companionSeconds, 0);
  state.overlayActive = true; model.tick(state, start + 10 * 86400000 + 120000);
  assert.equal(state.companionSeconds, 120);
});
test('journal keeps the most recent 50 entries and snapshots preserve remaining storage', () => {
  const state = model.create(start); for (let i = 0; i < 80; i++) model.interact(state, 'touch', start + i);
  assert.equal(state.journal.length, 50); assert.equal(state.journal[0].time, start + 79);
  model.focus(state, 'start', 25, start); model.snapshot(state, start + 10000);
  assert.equal(state.focusRemaining, 25 * 60000);
});
