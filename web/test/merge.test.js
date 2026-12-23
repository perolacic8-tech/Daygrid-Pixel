import test from 'node:test';
import assert from 'node:assert/strict';
import { changes, flatten, merge, readDocs, unflatten } from '../js/merge.js';

const DAY = 20808; // 21 December 2026
const meal = (id, day = DAY, kcal = 100) => ({ id, day, kcal });
const make = (meals = [], settings = { need: 2400 }) => ({ sample: false, settings, plan: [], subjects: [], grades: [], notes: [], meals });
const flat = (...args) => flatten(make(...args));
const ids = (entries) => [...entries.keys()].filter((k) => k.startsWith('meals')).sort();

test('entries survive being taken apart and put back in order', () => {
  const early = `aaaaaaaa${(1000).toString(36)}`;
  const late = `aaaaaaaa${(2000).toString(36)}`;
  const data = make([meal(early), meal(late)]);
  assert.deepEqual(unflatten(make(), flatten(data)), data);
  assert.deepEqual(unflatten(make(), new Map([...flatten(data)].reverse())).meals, data.meals);
});
test('new entries of both devices are kept', () => {
  const base = flat([meal('a')]);
  assert.deepEqual(ids(merge(flat([meal('a'), meal('b')]), base, flat([meal('a'), meal('c')]))), ['meals/a', 'meals/b', 'meals/c']);
});
test('a device that joins adds its entries but takes the shared settings', () => {
  const joined = merge(flat([meal('b')], { need: 2400, extra: 1 }), new Map(), flat([meal('a')], { need: 2900 }));
  assert.deepEqual(ids(joined), ['meals/a', 'meals/b']);
  assert.equal(joined.get('settings/need'), '2900');
  assert.equal(joined.get('settings/extra'), '1');
});
test('deleting works in both directions', () => {
  const base = flat([meal('a'), meal('b')]);
  assert.deepEqual(ids(merge(flat([meal('b')]), base, base)), ['meals/b']);
  assert.deepEqual(ids(merge(base, base, flat([meal('a')]))), ['meals/a']);
});
test('a change that was not shared yet wins over the shared copy', () => {
  const next = merge(flat([meal('a', DAY, 5)]), flat([meal('a')]), flat([meal('a', DAY, 7)]));
  assert.equal(JSON.parse(next.get('meals/a')).kcal, 5);
});
test('nothing is written when nothing changed', () => {
  const mine = flat([meal('a')]);
  const docs = [...changes(mine, new Map(), new Map())].map(([id, items]) => [id, { items }]);
  assert.deepEqual(docs.map(([id]) => id).sort(), ['meals-2026-12', 'settings']);
  const read = readDocs(docs);
  assert.deepEqual(read.entries, mine);
  assert.equal(changes(mine, read.entries, read.at).size, 0);
});
test('moving an entry to another month writes the new place before clearing the old one', () => {
  const before = flat([meal('a')]);
  const at = new Map([['meals/a', ['meals-2026-12']], ['settings/need', ['settings']]]);
  assert.deepEqual([...changes(flat([meal('a', DAY + 20)]), before, at)], [
    ['meals-2027-01', { a: JSON.stringify(meal('a', DAY + 20)) }], ['meals-2026-12', { a: null }],
  ]);
});
test('deleted entries are cleared, unknown documents ignored', () => {
  const read = readDocs([['meals-2026-12', { items: { a: null, b: JSON.stringify(meal('b')) } }], ['other', { items: { x: '1' } }], ['plan-2026-12', {}]]);
  assert.deepEqual([...read.entries.keys()], ['meals/b']);
  assert.deepEqual([...changes(new Map(), read.entries, read.at)], [['meals-2026-12', { b: null }]]);
});
test('a page changed on two devices is kept in both versions, other entries are not', () => {
  const note = (title) => new Map([['notes/a', JSON.stringify({ id: 'a', title })], ['meals/m', JSON.stringify(meal('m', DAY, title.length))]]);
  const copies = [];
  const next = merge(note('mine'), note('old'), note('theirs'), (n) => copies.push(n.title));
  assert.equal(JSON.parse(next.get('notes/a')).title, 'mine');
  assert.deepEqual(copies, ['theirs']);
  for (const [mine, base, shared] of [['old', 'old', 'theirs'], ['mine', 'old', 'old'], ['same', 'old', 'same']]) merge(note(mine), note(base), note(shared), () => assert.fail());
});
test('every page has its own document', () => {
  const data = { ...make(), notes: [{ id: 'a', title: '' }] };
  assert.ok(changes(flatten(data), new Map(), new Map()).has('notes-a'));
});
