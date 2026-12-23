import test from 'node:test';
import assert from 'node:assert/strict';
import { buildQuestion, childrenOf, docText, pathOf, searchNotes, textDoc, withInside } from '../js/notetext.js';
import { readAnswer } from '../js/ai.js';

const p = (text) => ({ type: 'paragraph', content: [{ type: 'text', text }] });
const note = (id, parent, title, text, at = 1) => ({ id, parent, icon: '', title, doc: text ? textDoc(text) : null, at });
const notes = [note('a', null, 'School', 'Classes'), note('b', 'a', 'Physics', 'Free fall is s = g t squared', 5), note('c', 'b', '', 'deep'), note('d', 'gone', 'Lost', 'x')];

test('a page becomes readable text', () => {
  const doc = { type: 'doc', content: [
    { type: 'heading', attrs: { level: 2 }, content: [{ type: 'text', text: 'Plan' }] },
    { type: 'taskList', content: [{ type: 'taskItem', attrs: { checked: true }, content: [p('done')] }, { type: 'taskItem', attrs: { checked: false }, content: [p('open'), { type: 'bulletList', content: [{ type: 'listItem', content: [p('inside')] }] }] }] },
    { type: 'paragraph', content: [{ type: 'text', text: 'a ' }, { type: 'text', text: 'bold', marks: [{ type: 'bold' }] }, { type: 'hardBreak' }, { type: 'text', text: 'word' }] },
  ] };
  assert.equal(docText(doc), '## Plan\n[x] done\n[ ] open\n  - inside\na bold\nword');
  assert.equal(docText(null), '');
  assert.equal(docText(textDoc('one\n\ntwo')), 'one\ntwo');
});
test('pages in pages', () => {
  assert.deepEqual(childrenOf(notes, null).map((n) => n.id), ['a', 'd']);
  assert.deepEqual([...withInside(notes, 'a')], ['a', 'b', 'c']);
  assert.deepEqual(pathOf(notes, notes[2]).map((n) => n.id), ['a', 'b']);
});
test('search looks at titles and text', () => {
  assert.deepEqual(searchNotes(notes, 'phys fall').map((f) => f.note.id), ['b']);
  assert.equal(searchNotes(notes, 'nothing').length, 0);
});
test('a question carries the open page first and says what is missing', () => {
  const data = { notes, plan: [], meals: [{ day: 20808, name: 'Egg', kcal: 100, protein: 9 }], grades: [], subjects: [], settings: { need: 2400, calorieGoal: 2400 } };
  const now = { day: 20808, min: 600 };
  const full = buildQuestion('What is free fall?', { data, openId: 'a', now });
  assert.ok(full.indexOf('"School"') < full.indexOf('"School / Physics"'));
  assert.ok(full.includes('Egg') && !full.includes('did not fit'));
  assert.ok(buildQuestion('free fall', { data, openId: null, now, room: 210 }).includes('3 older pages did not fit'));
});
test('Claude can sort something into the notes', () => {
  const { items } = readAnswer({ items: [{ type: 'note', title: 'Gift', text: 'A scarf' }, { type: 'note' }] }, { now: { day: 1, min: 0 }, subjects: [] });
  assert.deepEqual(items, [{ kind: 'note', title: 'Gift', text: 'A scarf' }]);
});
