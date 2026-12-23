// Connects data, pages and what the person clicks.
import * as V from './views.js';
import * as S from './store.js';
import * as D from './dates.js';
import { FOODS, findFoods, portion, dailyNeed, ACTIVITY } from './food.js';
import { readSentence } from './sentence.js';
import { fetchNba } from './live.js';
import { openForm, ask } from './forms.js';
import { aiReady, hasAi, sortWithAi } from './ai.js';
import { startSync, syncState } from './sync.js';
import { ask as askNotes, leaveNotes, noteActions, noteFromText, showNotes, startNotes } from './notes.js';
import { showColor } from './theme.js';
import { installState, startInstall, installApp } from './install.js';

const $ = (id) => document.getElementById(id);
const main = $('main');
const ui = {
  day: S.now().day, tell: '', heard: {}, picking: false, foodQuery: '', backup: '',
  subjectId: null, partId: null, points: 10, weight: 1, gradeTitle: '',
};
let nba = { state: 'loading' };
let page = '';

function selectSubject(id) {
  const { subjects } = S.getData();
  const subject = subjects.find((s) => s.id === id) ?? subjects[0];
  Object.assign(ui, { subjectId: subject?.id ?? null, partId: subject?.parts[0]?.id ?? null, points: 10, weight: 1, gradeTitle: '' });
}

/* ---------- Drawing ---------- */

function render() {
  const [wanted, wantedId] = location.hash.slice(1).split('/');
  const next = wanted in V.PAGES ? wanted : 'today';
  if (next !== 'notes') leaveNotes();
  const data = S.getData();
  showColor(data.settings.color);
  const subject = data.subjects.find((s) => s.id === ui.subjectId);
  if (!subject) selectSubject(null);
  else if (!subject.parts.some((p) => p.id === ui.partId)) ui.partId = subject.parts[0]?.id ?? null;

  const moved = next !== page;
  page = next;
  if (page === 'notes') {
    if (moved) {
      $('nav').innerHTML = V.nav(page);
      document.title = `${V.PAGES[page]} | Daygrid`;
      scrollTo(0, 0);
    }
    showNotes(main, wantedId);
    return;
  }
  // Drawing replaces the page, so typing position and unsaved text are put back afterwards.
  const active = document.activeElement;
  const focus = !moved && main.contains(active)
    ? { id: active.id, act: active.dataset.act, item: active.dataset.id, at: active.type === 'text' || active.type === 'search' ? active.selectionStart : null }
    : null;
  const typed = moved ? [] : [...main.querySelectorAll('input[id], textarea[id]:not([readonly]), select[id]')]
    .filter((e) => e.value !== (e.tagName === 'SELECT' ? [...e.options].find((o) => o.defaultSelected)?.value : e.defaultValue))
    .map((e) => [e.id, e.value]);

  $('nav').innerHTML = V.nav(page);
  main.innerHTML = V[page]({ data, now: S.now(), ui, nba, ai: hasAi(), canSave: !S.savingFails(), sync: syncState(), install: installState() });
  document.title = page === 'today' ? 'Daygrid' : `${V.PAGES[page]} | Daygrid`;
  if (page === 'me') typed.forEach(([id, value]) => { if ($(id)) $(id).value = value; });

  if (moved) scrollTo(0, 0);
  else if (focus) {
    const target = focus.id ? $(focus.id) : [...main.querySelectorAll(`[data-act="${focus.act}"]`)].find((e) => e.dataset.id === focus.item);
    target?.focus({ preventScroll: true });
    if (focus.at != null) target?.setSelectionRange?.(focus.at, focus.at);
  }
  if (moved && page === 'nba') loadNba();
}

let loading = 0;
async function loadNba() {
  const { teams } = S.getData().settings;
  if (!teams.length) return;
  const turn = ++loading;
  let result;
  try {
    result = { state: 'ready', ...(await fetchNba(teams)) };
  } catch (error) {
    console.warn('NBA games', error);
    result = nba.state === 'ready' ? nba : { state: 'error' };
  }
  // A newer request, for example after picking another team, wins.
  if (turn !== loading) return;
  nba = result;
  if (page === 'nba') render();
}

let toastTimer;
function toast(text, canUndo = true) {
  $('toast').innerHTML = `<p>${V.esc(text)}</p>${canUndo ? '<button type="button" data-act="undo" class="small">Undo</button>' : ''}`;
  $('toast').classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => $('toast').classList.remove('show'), 7000);
}

/* ---------- Dialogs ---------- */

const find = (list, id) => S.getData()[list].find((x) => x.id === id);
const number = (v) => (v === '' || v == null ? 0 : Number(v));

function planForm(item) {
  const p = item ?? S.newPlan({ day: ui.day });
  openForm({
    title: item ? 'Change plan' : 'Add to your day',
    fields: [
      { name: 'title', label: 'What?', value: p.title, attrs: 'required maxlength="120"' },
      { name: 'day', label: 'Day', type: 'date', value: D.dayToInput(p.day), attrs: 'required' },
      [{ name: 'start', label: 'Time (optional)', type: 'time', value: p.startMin == null ? '' : D.formatTime(p.startMin) },
        { name: 'duration', label: 'Minutes (optional)', type: 'number', value: p.durationMin ?? '', attrs: 'min="5" max="1439"' }],
      { name: 'exam', label: 'This is an exam', type: 'checkbox', value: p.exam },
      { name: 'due', label: 'This is a deadline', type: 'checkbox', value: p.due },
    ],
    save: (v) => {
      if (!v.title.trim()) return 'Please enter what you are planning.';
      const startMin = v.start ? D.parseTime(v.start) : null;
      S.put('plan', {
        ...p, title: v.title.trim(), day: D.inputToDay(v.day), startMin,
        durationMin: v.duration ? Number(v.duration) : null, exam: !!v.exam, due: !!v.due,
      });
      toast(item ? 'Changed' : `Added ${v.title.trim()}`);
    },
    remove: item && (() => { S.remove('plan', p.id); toast(`Deleted ${p.title}`); }),
  });
}

const mealDay = () => Math.min(ui.day, S.now().day);

function portionForm(food) {
  openForm({
    title: food.name,
    fields: [{ name: 'grams', label: 'How much, in g or ml?', type: 'number', value: food.grams, attrs: 'min="1" max="5000" required' }],
    html: '<div class="chips portions"></div><output class="figure"></output>',
    submit: 'Add',
    ready: (form) => {
      const show = () => {
        const p = portion(food, Number(form.grams.value));
        form.querySelector('output').textContent = `${p.kcal} kcal, ${p.protein} g protein`;
      };
      form.querySelector('.portions').innerHTML = [0.5, 1, 1.5, 2].map((x) => `<button type="button" data-grams="${food.grams * x}">${x === 0.5 ? 'Half a portion' : x === 1 ? 'One portion' : `${x} portions`}</button>`).join('');
      form.querySelector('.portions').addEventListener('click', (e) => {
        if (!e.target.dataset.grams) return;
        form.grams.value = e.target.dataset.grams;
        show();
      });
      form.grams.addEventListener('input', show);
      show();
    },
    save: (v) => addMeals([{ day: mealDay(), ...portion(food, Number(v.grams)) }]),
  });
}

function addMeals(meals) {
  ui.foodQuery = '';
  S.update((d) => ({ meals: [...d.meals, ...meals.map((m) => ({ ...m, id: S.newId() }))] }));
  toast(`Logged ${meals.map((m) => m.name).join(' and ')}, ${meals.reduce((sum, m) => sum + m.kcal, 0)} kcal`);
}

function mealForm(item, name = '') {
  const m = item ?? { id: S.newId(), day: mealDay(), name, kcal: '', protein: '', carbs: '', fat: '', fiber: '' };
  const amount = (key, label) => ({ name: key, label, type: 'number', value: m[key], attrs: 'min="0" max="1000" step="0.1"' });
  openForm({
    title: item ? 'Change entry' : 'Enter it yourself',
    fields: [
      { name: 'name', label: 'What?', value: m.name, attrs: 'required maxlength="80"' },
      { name: 'kcal', label: 'kcal', type: 'number', value: m.kcal, attrs: 'min="0" max="10000" required' },
      [amount('protein', 'Protein, g'), amount('carbs', 'Carbs, g')], [amount('fat', 'Fat, g'), amount('fiber', 'Fiber, g')],
    ],
    save: (v) => {
      if (!v.name.trim()) return 'Please enter what you ate.';
      const entry = { ...m, name: v.name.trim(), kcal: Math.round(Number(v.kcal)), protein: number(v.protein), carbs: number(v.carbs), fat: number(v.fat), fiber: number(v.fiber) };
      ui.foodQuery = '';
      S.put('meals', entry);
      toast(item ? 'Changed' : `Logged ${entry.name}, ${entry.kcal} kcal`);
    },
    remove: item && (() => { S.remove('meals', m.id); toast(`Deleted ${m.name}`); }),
  });
}

function needForm() {
  const b = S.getData().settings.body ?? { age: '', height: '', weight: '', sex: 'other', activity: 'some' };
  openForm({
    title: 'What does your body need?',
    fields: [
      [{ name: 'age', label: 'Age', type: 'number', value: b.age, attrs: 'min="13" max="100" required' },
        { name: 'sex', label: 'Calculate for', type: 'select', value: b.sex, options: [['other', 'No answer, use the middle'], ['male', 'Male body'], ['female', 'Female body']] }],
      [{ name: 'height', label: 'Height, cm', type: 'number', value: b.height, attrs: 'min="120" max="230" required' },
        { name: 'weight', label: 'Weight, kg', type: 'number', value: b.weight, attrs: 'min="30" max="250" step="0.1" required' }],
      { name: 'activity', label: 'How active are you?', type: 'select', value: b.activity, options: Object.entries(ACTIVITY) },
    ],
    html: '<p class="hint">This is an estimate, and only you can see it. Your real need can be a few hundred kcal higher or lower.</p>',
    submit: 'Work it out',
    save: (v) => {
      const body = { age: Number(v.age), height: Number(v.height), weight: Number(v.weight), sex: v.sex, activity: v.activity };
      const need = Math.max(1200, dailyNeed(body));
      S.update((d) => ({ settings: { ...d.settings, body, need, calorieGoal: need, proteinGoal: Math.round(body.weight * (body.activity === 'high' || body.activity === 'active' ? 1.4 : 1)) } }));
      toast(`You need about ${need} kcal a day. Your goal is set to the same.`);
    },
  });
}

function subjectForm(item) {
  const { terms } = S.getData().settings;
  const s = item ?? { id: S.newId(), name: '', weight: 1, target: 10, parts: S.defaultParts(), reports: {} };
  const partRow = (p) => `<div class="part" data-part="${V.esc(p.id)}"><label>Part<input name="part-name" value="${V.esc(p.name)}" maxlength="40" required></label>
    <label>Share<input name="part-share" type="number" min="0" max="100" step="0.1" value="${p.share}" required></label><button type="button" class="small" data-drop aria-label="Remove this part">Remove</button></div>`;
  openForm({
    title: item ? 'Edit subject' : 'Add subject',
    fields: [
      { name: 'name', label: 'Subject', value: s.name, attrs: 'required maxlength="60"' },
      [{ name: 'weight', label: 'Counts how many times? (0 = not at all)', type: 'number', value: s.weight, attrs: 'min="0" max="20" step="0.1" required' },
        { name: 'target', label: 'Target, points', type: 'number', value: s.target, attrs: 'min="0" max="15" required' }],
    ],
    html: `<fieldset><legend>What the grade is made of</legend><div class="parts">${s.parts.map(partRow).join('')}</div>
        <button type="button" class="small" data-more>Add a part</button><p class="hint">Shares can be percent or any other numbers. Only their ratio matters.</p></fieldset>
      <fieldset><legend>Points from your reports, if you have them</legend><div class="reports">${terms.map((t, i) => `<label>${V.esc(t)}<input name="report-${i}" type="number" min="0" max="15" value="${s.reports[t] ?? ''}"></label>`).join('')}</div>
        <p class="hint">A report replaces the calculated points of that half-year.</p></fieldset>`,
    ready: (form) => form.addEventListener('click', (e) => {
      if (e.target.closest('[data-more]')) form.querySelector('.parts').insertAdjacentHTML('beforeend', partRow({ id: S.newId(), name: '', share: 20 }));
      if (e.target.closest('[data-drop]')) e.target.closest('.part').remove();
    }),
    save: (v, form) => {
      const parts = [...form.querySelectorAll('.part')].map((row) => ({
        id: row.dataset.part, name: row.querySelector('[name=part-name]').value.trim(), share: Number(row.querySelector('[name=part-share]').value),
      }));
      if (!v.name.trim()) return 'Please enter a name.';
      if (!parts.some((p) => p.share > 0)) return 'At least one part needs a share above 0.';
      const reports = {};
      terms.forEach((t, i) => { if (v[`report-${i}`] !== '') reports[t] = Number(v[`report-${i}`]); });
      S.put('subjects', { ...s, name: v.name.trim(), weight: Number(v.weight), target: Number(v.target), parts, reports });
      if (!item) selectSubject(s.id);
      render();
      toast(item ? 'Subject changed' : `Added ${v.name.trim()}`);
    },
    remove: item && (() => {
      S.update((d) => ({ subjects: d.subjects.filter((x) => x.id !== s.id), grades: d.grades.filter((g) => g.subjectId !== s.id) }));
      toast(`Deleted ${s.name} and its grades`);
    }),
  });
}

function gradeForm(g) {
  const subject = find('subjects', g.subjectId);
  const { terms } = S.getData().settings;
  openForm({
    title: `Change grade in ${subject.name}`,
    fields: [
      [{ name: 'points', label: 'Points', type: 'number', value: g.points, attrs: 'min="0" max="15" step="1" required' },
        { name: 'weight', label: 'Counts how many times?', type: 'number', value: g.weight, attrs: 'min="0" max="20" step="0.1" required' }],
      { name: 'title', label: 'What was it?', value: g.title, attrs: 'maxlength="60"' },
      { name: 'partId', label: 'Part', type: 'select', value: g.partId, options: subject.parts.map((p) => [p.id, p.name]) },
      [{ name: 'term', label: 'Half-year', type: 'select', value: g.term, options: terms.map((t) => [t, t]) },
        { name: 'day', label: 'Date', type: 'date', value: D.dayToInput(g.day), attrs: 'required' }],
    ],
    save: (v) => {
      S.put('grades', { ...g, points: Number(v.points), weight: Number(v.weight), title: v.title.trim(), partId: v.partId, term: v.term, day: D.inputToDay(v.day) });
      toast('Grade changed');
    },
    remove: () => { S.remove('grades', g.id); toast('Grade deleted'); },
  });
}

/* ---------- Clicks ---------- */

const actions = {
  ...noteActions,
  'pick-day': (id) => { ui.day = Number(id); render(); },
  'shift-day': (id) => { ui.day += Number(id); render(); },
  'add-plan': () => planForm(),
  'open-plan': (id) => planForm(find('plan', id)),
  'toggle-plan': (id) => { const p = find('plan', id); S.put('plan', { ...p, done: !p.done }); },
  example: (text) => { ui.tell = text; render(); $('tell').focus(); },
  'pick-food': (name) => portionForm(FOODS.find((f) => f.name === name)),
  'add-meal': (query) => mealForm(null, query),
  'open-meal': (id) => mealForm(find('meals', id)),
  'repeat-meal': (id) => { const { id: _, ...meal } = find('meals', id); addMeals([{ ...meal, day: mealDay() }]); },
  'remove-meal': (id) => { const m = find('meals', id); S.remove('meals', id); toast(`Removed ${m.name}`); },
  need: needForm,
  'pick-color': (color) => S.write((d) => ({ settings: { ...d.settings, color } })),
  'pick-term': (term) => S.update((d) => ({ settings: { ...d.settings, term } })),
  'pick-subject': (id) => {
    selectSubject(id);
    render();
    if (matchMedia('(max-width: 900px)').matches) $('panel').scrollIntoView({ block: 'start', behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' });
  },
  'pick-part': (id) => { ui.partId = id; render(); },
  'add-subject': () => subjectForm(),
  'open-subject': (id) => subjectForm(find('subjects', id)),
  'open-grade': (id) => gradeForm(find('grades', id)),
  'remove-grade': (id) => { S.remove('grades', id); toast('Grade deleted'); },
  'pick-teams': () => { ui.picking = !ui.picking; render(); },
  'toggle-team': (id) => {
    ui.picking = true;
    S.update((d) => ({ settings: { ...d.settings, teams: d.settings.teams.includes(id) ? d.settings.teams.filter((t) => t !== id) : [...d.settings.teams, id] } }));
    loadNba();
  },
  install: () => installApp((text) => toast(text, false)),
  'undo-bar': () => { ui.heard = {}; S.undo(); },
  reload: () => { nba = nba.state === 'ready' ? nba : { state: 'loading' }; render(); loadNba(); },
  undo: () => { S.undo(); $('toast').classList.remove('show'); },
  backup: async () => {
    ui.backup = JSON.stringify(S.getData());
    render();
    try {
      await navigator.clipboard.writeText(ui.backup);
      toast('Backup copied. Paste it into a note or a file and keep it.', false);
    } catch {
      $('backup-text').select();
    }
  },
  'start-empty': () => {
    const empty = () => {
      S.update((d) => ({ ...S.emptyData(), settings: { ...S.emptyData().settings, name: d.settings.name, color: d.settings.color } }));
      toast('Everything is empty now');
    };
    if (S.getData().sample) empty();
    else ask({ title: 'Delete everything?', text: `Your plans, food, notes, grades and settings are removed${syncState() === 'off' ? ' from this device' : ' from all your devices'}. Make a backup first if you may want them back.`, yes: 'Delete everything', onYes: empty });
  },
};

// Puts what the bar understood into the right lists, as one step that can be undone.
function addSorted({ items, say }, trouble) {
  const { settings, subjects } = S.getData();
  const today = S.now().day;
  const plan = items.filter((i) => i.kind === 'plan').map(({ kind, ...p }) => S.newPlan(p));
  const meals = items.filter((i) => i.kind === 'meal').map(({ kind, ...m }) => ({ id: S.newId(), ...m }));
  const grades = items.filter((i) => i.kind === 'grade' && subjects.some((s) => s.id === i.subjectId)).map(({ kind, ...g }) => ({ id: S.newId(), term: settings.term, weight: 1, day: today, ...g }));
  const notes = items.filter((i) => i.kind === 'note').map((n) => noteFromText(n.title, n.text));
  const unknown = items.find((i) => i.kind === 'unknown-meal');
  const texts = [
    ...meals.map((m) => ({ kind: 'meal', text: `${m.name}, ${m.estimated ? 'about ' : ''}${m.kcal} kcal` })),
    ...plan.map((p) => ({ kind: 'plan', text: `${p.title}, ${p.due ? 'due ' : ''}${D.relativeDay(p.day, today)}${p.startMin == null ? '' : ` at ${D.formatTime(p.startMin)}`}` })),
    ...grades.map((g) => {
      const subject = subjects.find((s) => s.id === g.subjectId);
      return { kind: 'grade', text: `${subject.name}, ${g.points} points, ${subject.parts.find((p) => p.id === g.partId)?.name}` };
    }),
    ...notes.map((n) => ({ kind: 'note', text: n.title || 'Untitled', to: `notes/${n.id}` })),
  ];
  if (texts.length || unknown) ui.tell = '';
  ui.heard = { items: texts.length ? texts : null, say: trouble + (say || (texts.length || unknown ? '' : 'I could not tell where this belongs. Try "2 eggs" or "tomorrow 4pm gym".')) };
  if (texts.length) S.update((d) => ({ plan: [...d.plan, ...plan], meals: [...d.meals, ...meals], grades: [...d.grades, ...grades], notes: [...d.notes, ...notes] }));
  else render();
  if (page === 'today') $('tell').focus();
  if (unknown) {
    ui.day = today;
    mealForm(null, unknown.name);
  }
}

const forms = {
  ask: (v) => askNotes(v.text),
  tell: async (v) => {
    const note = v.text.trim();
    if (ui.heard.busy || !note) return;
    const { subjects } = S.getData();
    const context = { now: S.now(), subjects };
    let sorted = null;
    let trouble = '';
    // "note: ..." is clear enough without asking Claude.
    const [, noted] = note.match(/^(?:note|notiz|idea|idee)\s*:\s*(.+)$/is) ?? [];
    if (noted) sorted = { items: [{ kind: 'note', title: noted.slice(0, 120), text: noted.length > 120 ? noted : '' }], say: '' };
    else if (hasAi()) {
      ui.heard = { busy: true };
      render();
      try {
        sorted = await sortWithAi(note, context);
      } catch (error) {
        console.warn('Claude could not sort this', error);
        trouble = error?.code === 'rate_limited' ? 'Your Claude limit is reached, so this was sorted with simple rules. ' : 'Claude did not answer, so this was sorted with simple rules. ';
      }
    }
    sorted ??= { items: readSentence(note, { today: context.now.day, subjects }), say: '' };
    addSorted(sorted, trouble);
  },
  grade: (v) => {
    const { settings } = S.getData();
    const subject = find('subjects', ui.subjectId);
    if (!subject.parts.some((p) => p.id === ui.partId)) return;
    const grade = {
      id: S.newId(), subjectId: subject.id, term: settings.term, partId: ui.partId, points: ui.points,
      weight: ui.weight, title: v.title.trim(), day: S.now().day,
    };
    Object.assign(ui, { gradeTitle: '', weight: 1 });
    S.update((d) => ({ grades: [...d.grades, grade] }));
    toast(`Saved ${grade.points} points in ${subject.name}`);
  },
  settings: (v) => {
    const { settings, grades, subjects } = S.getData();
    const terms = v.terms.split('\n').map((t) => t.trim()).filter(Boolean);
    if (!terms.length || new Set(terms).size !== terms.length) return toast('Every half-year needs its own name', false);
    // Lines keep their position, so a changed line renames that half-year everywhere.
    const rename = new Map(settings.terms.map((t, i) => [t, terms[i]]));
    const lost = settings.terms.filter((t, i) => !terms[i] && (grades.some((g) => g.term === t) || subjects.some((s) => s.reports[t] != null)));
    if (lost.length) return toast(`${lost.join(', ')} still has grades. Delete those first.`, false);
    main.querySelectorAll('input, textarea').forEach((e) => { e.defaultValue = e.value; });
    S.update((d) => ({
      settings: {
        ...d.settings, name: v.name.trim(), need: Number(v.need), calorieGoal: Number(v.calorieGoal),
        proteinGoal: Number(v.proteinGoal), fiberGoal: Number(v.fiberGoal), terms, term: rename.get(d.settings.term) ?? terms[0],
      },
      grades: d.grades.map((g) => ({ ...g, term: rename.get(g.term) ?? g.term })),
      subjects: d.subjects.map((s) => ({ ...s, reports: Object.fromEntries(Object.entries(s.reports).map(([t, p]) => [rename.get(t) ?? t, p])) })),
    }));
    toast('Settings saved');
  },
  restore: (v) => {
    try {
      const restored = S.readData(v.text);
      $('restore-text').value = '';
      S.update(() => restored);
      toast('Backup loaded');
    } catch {
      toast('This is not a complete Daygrid backup. Copy all of it and try again.', false);
    }
  },
};

document.addEventListener('click', (e) => {
  const target = e.target.closest('[data-act]');
  if (target) actions[target.dataset.act]?.(target.dataset.id);
});
document.addEventListener('submit', (e) => {
  const name = e.target.dataset.form;
  if (!name) return;
  e.preventDefault();
  forms[name](Object.fromEntries(new FormData(e.target)));
});
main.addEventListener('input', (e) => {
  const { id, value } = e.target;
  if (id === 'tell') {
    ui.tell = value;
    if (ui.heard.items || ui.heard.say) {
      ui.heard = {};
      $('heard').innerHTML = '';
    }
  }
  if (id === 'grade-title') ui.gradeTitle = value;
  if (id === 'food-search') {
    ui.foodQuery = value;
    $('food-results').innerHTML = V.foodResults(value);
  }
  if (id === 'points' || id === 'grade-weight') {
    if (id === 'points') {
      ui.points = Number(value);
      e.target.style.setProperty('--at', ui.points / 15);
    } else ui.weight = Number(value);
    $('try-out').innerHTML = V.tryOut(find('subjects', ui.subjectId), S.getData(), ui);
  }
});
main.addEventListener('keydown', (e) => {
  if (e.target.id !== 'food-search' || e.key !== 'Enter') return;
  e.preventDefault();
  const [first] = findFoods(e.target.value);
  if (first) portionForm(first);
  else if (e.target.value.trim()) mealForm(null, e.target.value.trim());
});
addEventListener('hashchange', render);
S.onChange(render);

// Keeps "next in 20 min" right, and moves to the new day after midnight.
let clock = S.now();
function tick() {
  const now = S.now();
  if (now.day !== clock.day && ui.day === clock.day) ui.day = now.day;
  if ((now.min !== clock.min || now.day !== clock.day) && page === 'today') render();
  clock = now;
}
setInterval(tick, 10000);
document.addEventListener('visibilitychange', () => { if (!document.hidden) tick(); });
setInterval(() => { if (page === 'nba' && !document.hidden && !ui.picking) loadNba(); }, 120000);

render();
startNotes(toast);
startSync(render);
startInstall(render);
aiReady.then((ready) => { if (ready && (page === 'today' || page === 'notes')) render(); });
if ('serviceWorker' in navigator && location.protocol !== 'file:') {
  navigator.serviceWorker.register('sw.js').catch((error) => console.info('Offline use is not available here', error.message));
}
