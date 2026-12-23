// Everything the person enters lives in this browser, under one key. sync.js shares it between devices.
import { toDay } from './dates.js';
import { FOODS, portion } from './food.js';
import { flatten, merge, unflatten } from './merge.js';
import { textDoc } from './notetext.js';

const KEY = 'daygrid';
const UNDO_LIMIT = 20;
export const newId = () => Math.random().toString(36).slice(2, 10) + Date.now().toString(36);
export const now = () => {
  const d = new Date();
  return { day: toDay(d), min: d.getHours() * 60 + d.getMinutes() };
};

const defaultSettings = () => ({
  name: '', terms: ['Half-year 1', 'Half-year 2', 'Half-year 3', 'Half-year 4'], term: 'Half-year 1',
  need: 2400, calorieGoal: 2400, proteinGoal: 100, fiberGoal: 30, body: null, teams: [], color: 'purple',
});

export const emptyData = () => ({
  version: 1, sample: false, settings: defaultSettings(), plan: [], subjects: [], grades: [], meals: [], notes: [],
});

export const newPlan = (fields) => ({
  id: newId(), title: '', day: now().day, startMin: null, durationMin: null, due: false, exam: false, done: false, ...fields,
});
export const defaultParts = () => [
  { id: newId(), name: 'Written', share: 50 }, { id: newId(), name: 'Oral', share: 50 },
];

export function sampleData() {
  const { day } = now();
  const data = { ...emptyData(), sample: true };
  data.settings.term = data.settings.terms[2];
  const [t1, t2, t3] = data.settings.terms;
  const subject = (name, weight, target, reports, written, oral) => {
    const item = { id: newId(), name, weight, target, parts: defaultParts(), reports: { [t1]: reports[0], [t2]: reports[1] } };
    data.subjects.push(item);
    [[written, item.parts[0].id, 'Written exam'], [oral, item.parts[1].id, 'Oral']].forEach(([list, partId, title]) =>
      list.forEach((points, i) => data.grades.push({ id: newId(), subjectId: item.id, term: t3, partId, points, weight: 1, title, day: day - 50 + i * 20 })));
  };
  subject('Maths', 2, 12, [10, 11], [11], [12, 13]);
  subject('Technology', 2, 13, [12, 13], [14], [13]);
  subject('English', 1, 12, [11, 11], [12], [12]);
  subject('German', 1, 9, [8, 7], [7], [8, 9]);
  subject('Physics', 1, 8, [6, 5], [4], [5]);
  subject('History', 1, 10, [9, 10], [9], [11]);

  data.plan = [
    newPlan({ title: 'School', startMin: 465, durationMin: 330, done: true }),
    newPlan({ title: 'Maths exercises, page 84', startMin: 900, durationMin: 45, done: true }),
    newPlan({ title: 'Basketball practice', startMin: 1080, durationMin: 90 }),
    newPlan({ title: 'Read chapter 5', startMin: 1290, durationMin: 30 }),
    newPlan({ title: 'Pack the sports bag' }),
    newPlan({ title: 'Physics test', day: day + 1, startMin: 570, durationMin: 90, exam: true }),
    newPlan({ title: 'German essay', day: day + 3, due: true }),
    newPlan({ title: 'Dinner with friends', day: day + 4, startMin: 1140, durationMin: 120 }),
  ];
  const school = { id: newId(), parent: null, icon: '📚', title: 'School', doc: textDoc('Everything for my classes.'), at: Date.now() };
  data.notes = [school, { id: newId(), parent: school.id, icon: '🔬', title: 'Physics test', at: Date.now() + 1, doc: { type: 'doc', content: [
    { type: 'heading', attrs: { level: 2 }, content: [{ type: 'text', text: 'What comes up' }] },
    { type: 'taskList', content: [['Newton\'s laws', true], ['Free fall', false], ['Energy and work', false]].map(([text, checked]) => ({
      type: 'taskItem', attrs: { checked }, content: [{ type: 'paragraph', content: [{ type: 'text', text }] }] })) },
    ...textDoc('Free fall: v = g · t and s = ½ · g · t²').content,
  ] } }];
  const days = [
    [['Muesli', 80], ['Banana', 120], ['Döner', 400]],
    [['Oats', 80], ['Milk', 250], ['Spaghetti Bolognese', 500], ['Apple', 150], ['Pizza Margherita', 350]],
    [['Bread, mixed', 150], ['Cheese, Gouda', 60], ['Schnitzel', 200], ['Fries', 200], ['Cola', 330], ['Skyr', 300]],
    [['Oats', 80], ['Milk', 250], ['Chicken breast', 200], ['Rice, cooked', 300], ['Broccoli', 200], ['Nuts, mixed', 40]],
    [['Roll', 120], ['Nutella', 40], ['Lasagne', 450], ['Protein shake', 330], ['Fries', 200], ['Burger', 220]],
    [['Muesli', 80], ['Yoghurt, plain', 200], ['Curry with rice', 500], ['Chocolate, milk', 50], ['Bread, mixed', 150], ['Hummus', 80]],
    [['Oats', 80], ['Milk', 250], ['Banana', 120], ['Pasta with tomato sauce', 450], ['Skyr', 300], ['Almonds', 30]],
  ];
  data.meals = days.flatMap((foods, i) =>
    foods.map(([name, grams]) => ({ id: newId(), day: day - 6 + i, ...portion(FOODS.find((f) => f.name === name), grams) })));
  return data;
}

// Accepts saved data and backups; anything that is not Daygrid data is refused.
export function readData(raw) {
  const parsed = JSON.parse(raw);
  const blank = emptyData();
  const lists = ['plan', 'subjects', 'grades', 'meals'];
  if (!parsed || typeof parsed.settings !== 'object' || !lists.every((k) => Array.isArray(parsed[k]))) {
    throw new Error('This file is not a Daygrid backup.');
  }
  return { ...blank, ...parsed, settings: { ...blank.settings, ...parsed.settings } };
}

function load() {
  try {
    const raw = localStorage.getItem(KEY);
    if (raw) return readData(raw);
  } catch (error) {
    console.warn('Saved data could not be read', error);
    try {
      // Keep the unreadable text, so that starting fresh does not destroy it.
      localStorage.setItem(`${KEY}-unreadable`, localStorage.getItem(KEY));
    } catch { /* storage is unavailable */ }
  }
  return sampleData();
}

let data = load();
let saveFailed = false;
const history = [];
const listeners = new Set();
export const getData = () => data;
export const savingFails = () => saveFailed;
export const onChange = (fn) => listeners.add(fn);

function commit(next) {
  data = next;
  try {
    localStorage.setItem(KEY, JSON.stringify(data));
    saveFailed = false;
  } catch {
    saveFailed = true;
  }
  listeners.forEach((fn) => fn());
}

export function update(change) {
  const before = data;
  const after = { ...data, ...change(data) };
  history.push({ before, after });
  if (history.length > UNDO_LIMIT) history.shift();
  commit(after);
}
// Saves without a step for undo, for typing in notes: the editor has its own undo.
export const write = (change) => commit({ ...data, ...change(data) });
export function undo() {
  if (!history.length) return;
  const { before, after } = history.pop();
  // Entries can have come from another device since then. Those stay, only the own change is taken back.
  commit(data === after ? before : unflatten(data, merge(flatten(before), flatten(after), flatten(data))));
}
// Text still being typed is saved before entries of other devices are compared with it.
const pending = new Set();
export const beforeSharing = (fn) => pending.add(fn);
export const savePending = () => pending.forEach((fn) => fn());
// Takes over entries from another device.
export function adopt(next) {
  if (data.sample !== next.sample) history.length = 0;
  commit(next);
}
export const put = (list, item) =>
  update((d) => ({ [list]: d[list].some((x) => x.id === item.id) ? d[list].map((x) => (x.id === item.id ? item : x)) : [...d[list], item] }));
export const remove = (list, id) => update((d) => ({ [list]: d[list].filter((x) => x.id !== id) }));

// Another open tab saved something: show that instead of overwriting it later.
addEventListener('storage', (e) => {
  if (e.key !== KEY || !e.newValue) return;
  history.length = 0;
  data = readData(e.newValue);
  listeners.forEach((fn) => fn());
});
