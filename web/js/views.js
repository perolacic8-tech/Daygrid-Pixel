// Turns data into HTML. Nothing here changes data.
import * as D from './dates.js';
import * as F from './food.js';
import * as G from './grades.js';
import { icon } from './icons.js';

export const esc = (value) =>
  String(value ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);
const cap = (s) => s[0].toUpperCase() + s.slice(1);
const num = (n) => Math.round(n).toLocaleString('en-GB');
const one = (n) => (Math.round(n * 10) / 10).toFixed(1);
const button = (act, label, { id = '', cls = '', extra = '' } = {}) =>
  `<button type="button" class="${cls}" data-act="${act}" data-id="${esc(id)}" ${extra}>${label}</button>`;
const iconButton = (act, name, label, options = {}) =>
  button(act, icon(name), { ...options, cls: `round ${options.cls ?? ''}`, extra: `aria-label="${esc(label)}" title="${esc(label)}"` });

export const PAGES = { today: 'Today', food: 'Food', grades: 'Grades', nba: 'NBA', me: 'Me' };

export const nav = (page) => `
  <a class="brand" href="#today"><img src="icons/icon-192.png" alt="" width="40" height="40"><span>Daygrid</span></a>
  <ul>${Object.entries(PAGES).map(([key, label]) => `
    <li><a href="#${key}" ${key === page ? 'aria-current="page"' : ''}>${icon(key)}<span>${label}</span></a></li>`).join('')}
  </ul>`;

const sampleNote = (data) => data.sample ? `
  <aside class="note"><p>These are sample entries, so you can look around.</p>${button('start-empty', 'Start with my own', { cls: 'small' })}</aside>` : '';

const dayStrip = (selected, today, marked) => {
  const monday = D.mondayOf(selected);
  return `<div class="strip">
    ${iconButton('shift-day', 'left', 'Previous week', { id: -7 })}
    ${Array.from({ length: 7 }, (_, i) => monday + i).map((day) => `
      <button type="button" class="day" data-act="pick-day" data-id="${day}" aria-pressed="${day === selected}" ${day === today ? 'data-today' : ''}
        aria-label="${D.formatDay(day, { weekday: 'long', day: 'numeric', month: 'long' })}">
        <span>${D.formatDay(day, { weekday: 'short' })}</span><b>${D.formatDay(day, { day: 'numeric' })}</b><i ${marked(day) ? '' : 'hidden'}></i></button>`).join('')}
    ${iconButton('shift-day', 'right', 'Next week', { id: 7 })}
  </div>`;
};

/* ---------- Today ---------- */

const endOf = (p) => p.startMin + (p.durationMin ?? 0);

function planRow(p, now, showDay) {
  const past = p.startMin != null && (p.day < now.day || (p.day === now.day && endOf(p) <= now.min));
  const facts = [
    showDay && cap(D.relativeDay(p.day, now.day)), p.exam && 'Exam', p.due && 'Due', p.durationMin && D.formatDuration(p.durationMin),
  ].filter(Boolean).join(', ');
  return `<li class="row ${p.done ? 'done' : ''} ${past ? 'past' : ''} ${p.exam ? 'exam' : ''}">
    <time>${p.startMin == null ? '' : D.formatTime(p.startMin)}</time>
    <button type="button" class="what" data-act="open-plan" data-id="${esc(p.id)}"><b>${esc(p.title)}</b>${facts ? `<span>${facts}</span>` : ''}</button>
    <button type="button" class="check" role="checkbox" aria-checked="${p.done}" data-act="toggle-plan" data-id="${esc(p.id)}" aria-label="Done: ${esc(p.title)}">${icon('check')}</button></li>`;
}

const byTime = (a, b) => (a.startMin ?? 1440) - (b.startMin ?? 1440);

function dayPlan(day, now, data) {
  const own = data.plan.filter((p) => p.day === day).sort(byTime);
  const groups = [
    ['Morning', own.filter((p) => p.startMin != null && p.startMin < 720)],
    ['Afternoon', own.filter((p) => p.startMin >= 720 && p.startMin < 1020)],
    ['Evening', own.filter((p) => p.startMin >= 1020)],
    ['Any time', own.filter((p) => p.startMin == null)],
  ];
  if (day === now.day) {
    groups.push(['Still open from before', data.plan.filter((p) => p.day < day && p.startMin == null && !p.done), true]);
    groups.push(['Coming up', data.plan.filter((p) => p.day > day && p.day <= day + 7 && (p.exam || p.due) && !p.done).sort((a, b) => a.day - b.day), true]);
  }
  const shown = groups.filter(([, list]) => list.length);
  if (!own.length) shown.unshift(null);
  return shown.map((group) => group
    ? `<h3>${group[0]}</h3><ul class="rows">${group[1].map((p) => planRow(p, now, group[2])).join('')}</ul>`
    : `<p class="empty">Nothing planned for this day yet. ${button('add-plan', 'Add something', { cls: 'link' })}</p>`).join('');
}

function nextUp(now, data) {
  const next = data.plan.filter((p) => p.day === now.day && p.startMin != null && !p.done && endOf(p) > now.min).sort(byTime)[0];
  if (!next) {
    const first = data.plan.filter((p) => p.day === now.day + 1 && p.startMin != null).sort(byTime)[0];
    return `<div class="next"><span>Nothing more at a fixed time today</span><b>${first ? `Tomorrow starts at ${D.formatTime(first.startMin)} with ${esc(first.title)}` : 'Tomorrow is still free'}</b></div>`;
  }
  const running = next.startMin <= now.min;
  return `<div class="next"><span>${running ? `Now, ${D.formatDuration(endOf(next) - now.min)} left` : `Next, in ${D.formatDuration(next.startMin - now.min)}`}</span>
    <b>${D.formatTime(next.startMin)} ${esc(next.title)}</b>${iconButton('toggle-plan', 'check', `Done: ${next.title}`, { id: next.id })}</div>`;
}

function rings(day, now, data) {
  const s = data.settings;
  const eaten = F.totals(data.meals.filter((m) => m.day === day));
  const plan = data.plan.filter((p) => p.day === day);
  const done = plan.filter((p) => p.done).length;
  const list = [
    ['Food', `${num(eaten.kcal)} of ${num(s.calorieGoal)} kcal`, eaten.kcal / s.calorieGoal, 'blush'],
    ['Protein', `${eaten.protein} of ${s.proteinGoal} g`, eaten.protein / s.proteinGoal, 'ice'],
    ['Plan', `${done} of ${plan.length} done`, plan.length ? done / plan.length : 0, 'lilac'],
  ];
  const arcs = list.map(([, , value, tone], i) => {
    const r = 63 - i * 18;
    const length = 2 * Math.PI * r;
    const filled = Math.min(value, 1) * length;
    return `<circle class="track" cx="75" cy="75" r="${r}"/>${filled ? `<circle class="arc" cx="75" cy="75" r="${r}" stroke="var(--${tone})" stroke-dasharray="${filled} ${length}"/>` : ''}`;
  }).join('');
  return `<section class="card rings"><h2>${day === now.day ? 'Your day so far' : cap(D.relativeDay(day, now.day))}</h2><div>
    <svg viewBox="0 0 150 150" aria-hidden="true">${arcs}</svg>
    <dl>${list.map(([name, text, value, tone]) => `<div style="--c:var(--${tone})"><dt>${name}</dt><dd>${text}</dd><dd class="pct">${Math.round(value * 100)}%</dd></div>`).join('')}</dl>
  </div></section>`;
}

function averageRing(data) {
  const { average } = G.overall(data.subjects, data.grades, data.settings.terms);
  if (average == null) return '';
  const length = 2 * Math.PI * 42;
  return `<a class="score" href="#grades" aria-label="Grade average ${one(average)} points">
    <svg viewBox="0 0 100 100" aria-hidden="true"><circle cx="50" cy="50" r="42"/><circle class="arc" cx="50" cy="50" r="42" stroke-dasharray="${(average / G.MAX) * length} ${length}"/></svg>
    <b>${one(average)}</b><span>points</span></a>`;
}

const greeting = (min) => (min < 300 ? 'Still up' : min < 720 ? 'Good morning' : min < 1080 ? 'Good afternoon' : 'Good evening');
const EXAMPLES = ['Tomorrow 4pm gym, then 45 min maths', 'Ate 2 eggs and a banana', 'Essay by Friday'];

export function today({ data, now, ui }) {
  return `
  <header class="top"><div><p>${D.formatDay(now.day, { weekday: 'long', day: 'numeric', month: 'long' })}</p>
    <h1>${greeting(now.min)}, ${esc(data.settings.name || 'sir')}</h1></div>${averageRing(data)}</header>
  ${sampleNote(data)}
  <div class="board">
    <section class="card plan">${dayStrip(ui.day, now.day, (day) => data.plan.some((p) => p.day === day))}${nextUp(now, data)}
      <div class="bar"><h2>${ui.day === now.day ? 'Your day' : cap(D.relativeDay(ui.day, now.day))}</h2><span>
        ${ui.day === now.day ? '' : button('pick-day', 'Back to today', { id: now.day, cls: 'small' })}${button('add-plan', `${icon('plus')} Add`, { cls: 'small' })}</span></div>
      ${dayPlan(ui.day, now, data)}</section>
    <div class="side">
      <section class="card tell"><div class="orb" aria-hidden="true"></div>
        <div><h2>Tell me your day</h2><p>What you plan or what you ate, in English or German.</p></div>
        <form data-form="tell"><input id="tell" name="text" autocomplete="off" maxlength="400" aria-label="Tell me your day" placeholder="Morgen 18 Uhr Training" value="${esc(ui.tell)}">
          <button class="round" aria-label="Add">${icon('send')}</button></form>
        <div class="chips">${EXAMPLES.map((e) => button('example', esc(e), { id: e })).join('')}</div></section>
      ${rings(ui.day, now, data)}
    </div>
  </div>
  <div class="actions"><a class="btn pink" href="#food">${icon('food')} Log food</a><a class="btn pale" href="#grades">${icon('grades')} Add a grade</a></div>`;
}

/* ---------- Food ---------- */

// Bars hang from the line of what the body needs: down is a deficit, up is a surplus.
function balanceChart(list, now, selected) {
  const top = Math.max(600, ...list.map((b) => Math.abs(b.balance ?? 0)));
  return `<div class="balance"><p class="axis">What you need</p>${list.map(({ day, eaten, balance }) => {
    const height = balance == null ? 0 : (Math.abs(balance) / top) * 100;
    const label = balance == null ? 'none' : `${balance > 0 ? '+' : balance < 0 ? '−' : ''}${num(Math.abs(balance))}`;
    return `<button type="button" data-act="pick-day" data-id="${day}" aria-pressed="${day === selected}" class="${balance > 0 ? 'over' : 'under'} ${day === now.day ? 'open' : ''}"
      aria-label="${D.formatDay(day, { weekday: 'long' })}: ${balance == null ? 'nothing logged' : `${num(eaten)} kcal eaten, ${num(Math.abs(balance))} ${balance < 0 ? 'below' : 'above'} your need`}">
      <span class="half up">${balance > 0 ? `<b>${label}</b><i style="height:${height}%"></i>` : ''}</span>
      <span class="half down">${balance > 0 ? '' : `<i style="height:${height}%"></i><b>${label}</b>`}</span>
      <em>${day === now.day ? 'Today' : D.formatDay(day, { weekday: 'short' })}</em></button>`;
  }).join('')}</div>`;
}

export const foodResults = (query) => {
  const found = F.findFoods(query).slice(0, 6);
  if (query.trim().length < 2) return '';
  return `${found.map((f) => {
    const p = F.portion(f, f.grams);
    return `<li>${button('pick-food', `<b>${esc(f.name)}</b><span>${f.grams} g, ${num(p.kcal)} kcal, ${p.protein} g protein</span>`, { id: f.name })}</li>`;
  }).join('')}<li>${button('add-meal', `<b>${found.length ? 'Something else' : 'Not in the list yet'}</b><span>Enter the values yourself</span>`, { id: query })}</li>`;
};

export function food({ data, now, ui }) {
  const s = data.settings;
  const day = Math.min(ui.day, now.day);
  const meals = data.meals.filter((m) => m.day === day);
  const sum = F.totals(meals);
  const days = Array.from({ length: 7 }, (_, i) => now.day - 6 + i);
  const list = F.balances(data.meals, s.need, days);
  const full = list.filter((b) => b.day < now.day && b.balance != null);
  const total = full.reduce((t, b) => t + b.balance, 0);
  const veryLow = full.filter((b) => b.eaten < s.need * 0.6).length;
  const gap = s.need - sum.kcal;
  const seen = new Map();
  [...data.meals].reverse().forEach((m) => seen.has(m.name) || seen.set(m.name, m));
  const when = day === now.day ? 'today' : D.relativeDay(day, now.day);
  const nutrients = [['Protein', sum.protein, s.proteinGoal, 'ice'], ['Fiber', sum.fiber, s.fiberGoal, 'lilac']];
  const dayName = day === now.day ? 'Today' : cap(D.relativeDay(day, now.day));
  return `<header class="top"><div><h1>Food</h1><p>Your body needs about ${num(s.need)} kcal a day</p></div>
    ${button('need', s.body ? 'Change what I need' : 'Work out what I need', { cls: s.body ? 'small' : 'btn pale' })}</header>
  ${sampleNote(data)}
  <div class="board">
    <section class="card verdict"><h2>${dayName}</h2>
      <p class="figure"><b>${meals.length ? num(Math.abs(gap)) : num(s.need)}</b> kcal ${!meals.length ? 'to go, nothing logged yet' : gap >= 0 ? (day === now.day ? 'below what you need so far' : 'deficit') : 'more than you need'}</p>
      <div class="gauge" role="img" aria-label="${num(sum.kcal)} kcal eaten, goal ${num(s.calorieGoal)}, need ${num(s.need)}"><i style="width:${Math.min(100, (sum.kcal / Math.max(s.need, s.calorieGoal, sum.kcal)) * 100)}%"></i>${s.calorieGoal === s.need ? '' : `<em style="left:${(s.calorieGoal / Math.max(s.need, s.calorieGoal, sum.kcal)) * 100}%"></em>`}</div>
      <p class="ends"><span>${num(sum.kcal)} eaten</span><span>${s.calorieGoal === s.need ? '' : `your goal ${num(s.calorieGoal)}, `}need ${num(s.need)}</span></p>
      <h3>What is missing ${when}</h3>
      <ul class="bars">${nutrients.map(([name, value, goal, tone]) => `<li style="--c:var(--${tone})"><span>${name}</span><i><u style="width:${Math.min(100, (value / goal) * 100)}%"></u></i><b>${value >= goal ? 'reached' : `${goal - value} g short`}</b></li>`).join('')}</ul>
      <p class="hint">Also eaten: ${sum.carbs} g carbs and ${sum.fat} g fat.</p></section>
    <section class="card"><h2>Last seven days</h2>
      <p>${full.length ? `Over ${full.length} full ${full.length === 1 ? 'day' : 'days'} you are ${num(Math.abs(total))} kcal ${total < 0 ? 'in deficit' : 'over your need'}, about ${num(Math.abs(total) / full.length)} a day.` : 'Log a full day to see your balance here.'}</p>
      ${balanceChart(list, now, day)}
      ${veryLow ? `<p class="care">${veryLow === 1 ? 'One day was' : `${veryLow} days were`} far below what your body uses. If that is not just missing entries, eat more on those days.</p>` : ''}</section>
  </div>
  <section class="card log"><div class="bar"><h2>${day === now.day ? 'What did you eat?' : `What did you eat ${/^\d/.test(when) ? `on ${when}` : when === 'yesterday' ? when : `on ${when}`}?`}</h2>${day === now.day ? '' : button('pick-day', 'Back to today', { id: now.day, cls: 'small' })}</div>
    <input id="food-search" type="search" autocomplete="off" placeholder="Search, for example Döner or Haferflocken" aria-label="Search a food" value="${esc(ui.foodQuery)}">
    <ul id="food-results" class="results">${foodResults(ui.foodQuery)}</ul>
    ${seen.size ? `<h3>Again</h3><div class="chips">${[...seen.values()].slice(0, 8).map((m) => button('repeat-meal', esc(m.name), { id: m.id })).join('')}</div>` : ''}
    ${meals.length ? `<h3>${dayName}</h3><ul class="rows">${meals.map((m) => `<li class="row">
      <button type="button" class="what" data-act="open-meal" data-id="${esc(m.id)}"><b>${esc(m.name)}</b><span>${m.protein ?? 0} g protein, ${m.carbs ?? 0} g carbs, ${m.fat ?? 0} g fat</span></button>
      <span class="amount">${num(m.kcal)} kcal</span>${iconButton('remove-meal', 'close', `Remove ${m.name}`, { id: m.id })}</li>`).join('')}</ul>` : ''}
  </section>`;
}

/* ---------- Grades ---------- */

const light = (points) => (points == null ? 0 : Math.max(0.08, points / G.MAX));

export function tryOut(subject, data, ui) {
  const { term } = data.settings;
  const before = G.termAverage(subject, term, data.grades);
  const after = G.averageWith(subject, term, data.grades, ui.partId, ui.points, ui.weight);
  const counts = after != null && subject.parts.find((p) => p.id === ui.partId)?.share > 0 && ui.weight > 0;
  return `<p class="figure"><b>${ui.points}</b> points, a ${G.schoolGrade(ui.points)}</p>
    <p>${!counts ? 'This part does not count, so your average stays the same.'
      : before == null ? `Your half-year would start at ${one(after)}.`
        : Math.abs(after - before) < 0.05 ? `Your half-year stays at ${one(before)}.`
          : `Your half-year goes ${after > before ? 'up' : 'down'} from ${one(before)} to ${one(after)}.`}</p>`;
}

function subjectPanel(subject, data, ui) {
  const { term } = data.settings;
  const average = G.termAverage(subject, term, data.grades);
  const result = G.termPoints(subject, term, data.grades);
  const own = data.grades.filter((g) => g.subjectId === subject.id && g.term === term).sort((a, b) => b.day - a.day);
  const part = subject.parts.find((p) => p.id === ui.partId);
  const needed = part?.share > 0 ? G.pointsNeeded(subject, term, data.grades, part.id) : null;
  const goal = result.final ? `Your report says ${result.points}.`
    : result.points != null && result.points >= subject.target ? `Target of ${subject.target} reached.`
      : needed == null ? `One more grade in ${esc(part?.name ?? 'this part')} is not enough for your target of ${subject.target}.`
        : `${needed} points next in ${esc(part.name)} bring you to your target of ${subject.target}.`;
  return `<section class="card panel" id="panel" style="--light:${light(result.points)}">
    <div class="bar"><h2>${esc(subject.name)}</h2>${button('open-subject', 'Edit subject', { id: subject.id, cls: 'small' })}</div>
    <p>${average == null ? 'No grades in this half-year yet.' : `Average ${one(average)}. `}${goal}</p>
    <form data-form="grade" class="try"><fieldset><legend>Which part?</legend><div class="seg">${subject.parts.map((p) => `
        <button type="button" data-act="pick-part" data-id="${esc(p.id)}" aria-pressed="${p.id === ui.partId}">${esc(p.name)}</button>`).join('')}</div></fieldset>
      <output id="try-out">${tryOut(subject, data, ui)}</output>
      <input id="points" type="range" min="0" max="15" step="1" value="${ui.points}" aria-label="Points" style="--at:${ui.points / 15}">
      <div class="pair"><label>What was it? (optional)<input id="grade-title" name="title" maxlength="60" autocomplete="off" value="${esc(ui.gradeTitle)}"></label>
        <label>Counts<select id="grade-weight" name="weight">${[[1, 'once'], [2, 'twice'], [3, 'three times'], [0.5, 'half'], [0, 'not at all']].map(([v, l]) => `<option value="${v}" ${v === ui.weight ? 'selected' : ''}>${l}</option>`).join('')}</select></label></div>
      <button class="btn pink">Save as my grade</button></form>
    ${own.length ? `<h3>Grades in ${esc(term)}</h3><ul class="rows">${own.map((g) => `<li class="row"><b class="points">${g.points}</b>
      <button type="button" class="what" data-act="open-grade" data-id="${esc(g.id)}"><b>${esc(g.title || subject.parts.find((p) => p.id === g.partId)?.name || 'Grade')}</b>
      <span>${esc(subject.parts.find((p) => p.id === g.partId)?.name ?? 'Deleted part')}, ${D.formatDay(g.day, { day: 'numeric', month: 'short' })}${g.weight === 1 ? '' : g.weight === 0 ? ', does not count' : `, counts ${g.weight}×`}</span></button>
      ${iconButton('remove-grade', 'close', 'Delete this grade', { id: g.id })}</li>`).join('')}</ul>` : ''}
  </section>`;
}

export function grades({ data, ui }) {
  const { terms, term } = data.settings;
  const all = G.overall(data.subjects, data.grades, terms);
  const now = G.overall(data.subjects, data.grades, [term]);
  const grade = all.average == null ? null : G.finalGrade(all.average);
  const subject = data.subjects.find((s) => s.id === ui.subjectId);
  return `<header class="top"><div><h1>Grades</h1><p>${all.average == null ? 'Points from 0 to 15, counted the way you want' :
    `${one(all.average)} points across all half-years${grade ? `, which equals a ${grade.toFixed(1)}` : ''}`}</p></div>${averageRing(data)}</header>
  ${sampleNote(data)}
  <div class="bar terms"><div class="seg" role="group" aria-label="Half-year">${terms.map((t) => button('pick-term', esc(t), { id: t, extra: `aria-pressed="${t === term}"` })).join('')}</div>
    ${button('add-subject', `${icon('plus')} Subject`, { cls: 'small' })}</div>
  ${data.subjects.length ? `<div class="board grades"><div>
    <section class="card"><p>${now.average == null ? `No results in ${esc(term)} yet.` : `${esc(term)}: ${one(now.average)} points on average.`}
      ${all.below.length ? ` Below 5 points so far: ${all.below.map((r) => `${esc(r.subject.name)} (${esc(r.term)}, ${r.points})`).join(', ')}.` : ''}</p>
      <div class="orbs">${data.subjects.map((s) => {
        const { points, final } = G.termPoints(s, term, data.grades);
        const state = points == null ? 'no grade yet' : points >= s.target ? 'target reached' : `${s.target - points} to target`;
        return `<button type="button" class="subject" data-act="pick-subject" data-id="${esc(s.id)}" aria-pressed="${s.id === ui.subjectId}" style="--light:${light(points)}">
          <span class="orb"><b>${points ?? '?'}</b></span><b>${esc(s.name)}</b><span>${final ? 'from your report' : state}</span></button>`;
      }).join('')}</div></section></div>
    ${subject ? subjectPanel(subject, data, ui) : `<section class="card"><p class="empty">Pick a subject to try out or add a grade.</p></section>`}</div>`
    : `<section class="card"><p class="empty">Add your first subject. You decide which parts it has, how much each one counts, and you can change all of it later.</p>${button('add-subject', `${icon('plus')} Add subject`, { cls: 'btn pink' })}</section>`}`;
}

/* ---------- NBA ---------- */

function gameCard(g) {
  const upcoming = g.state === 'pre';
  const time = new Intl.DateTimeFormat('en-GB', { weekday: 'short', hour: '2-digit', minute: '2-digit' }).format(g.date);
  const team = (t, other) => `<div class="team ${!upcoming && t.score > other.score ? 'ahead' : ''}"><i style="background:${t.color}">${esc(t.short)}</i>
    <span><b>${esc(t.name)}</b>${t.record ? `<small>${esc(t.record)}</small>` : ''}</span>${upcoming ? '' : `<strong>${t.score}</strong>`}</div>`;
  return `<li class="card game ${g.state}" style="--home:${g.home.color};--away:${g.away.color}"><p>${upcoming ? time : esc(g.detail)}</p>${team(g.away, g.home)}${team(g.home, g.away)}</li>`;
}

export function nba({ nba: feed }) {
  const games = feed.state === 'ready' ? feed.value : [];
  const groups = [
    ['Live now', games.filter((g) => g.state === 'in')],
    ['Results', games.filter((g) => g.state === 'post').sort((a, b) => b.date - a.date)],
    ['Next games', games.filter((g) => g.state === 'pre').sort((a, b) => a.date - b.date)],
  ].filter(([, list]) => list.length);
  return `<header class="top"><div><h1>NBA</h1><p>Yesterday, today and tomorrow, in your local time</p></div>${button('reload', 'Refresh', { cls: 'small' })}</header>
  ${groups.map(([name, list]) => `<h2>${name}</h2><ul class="games">${list.map(gameCard).join('')}</ul>`).join('') ||
    `<section class="card"><p class="empty">${feed.state === 'loading' ? 'Loading the scores.' : feed.state === 'error' ? `The scores could not be loaded here. You can <a href="https://www.espn.com/nba/scoreboard" target="_blank" rel="noopener noreferrer">see them on ESPN</a>.` : 'No games in these three days.'}</p></section>`}`;
}

/* ---------- Me ---------- */

export function me({ data, ui, canSave }) {
  const s = data.settings;
  const field = (name, label, value, attrs) => `<label>${label}<input id="set-${name}" name="${name}" value="${esc(value)}" ${attrs}></label>`;
  return `<header class="top"><div><h1>Me</h1><p>Your settings and your data</p></div></header>
  ${sampleNote(data)}
  <div class="board even"><form class="card form" data-form="settings"><h2>Settings</h2>
    ${field('name', 'How should Daygrid greet you?', s.name, 'maxlength="40" autocomplete="off" placeholder="sir"')}
    <div class="pair">${field('need', 'kcal your body needs a day', s.need, 'type="number" min="1200" max="8000" required')}${field('calorieGoal', 'kcal you want to eat a day', s.calorieGoal, 'type="number" min="1200" max="8000" required')}</div>
    ${s.calorieGoal < s.need * 0.8 ? '<p class="care">This goal is far below what your body uses. Talk to a doctor before you eat this little for longer, above all while you are still growing.</p>' : ''}
    <div class="pair">${field('proteinGoal', 'Protein goal, g', s.proteinGoal, 'type="number" min="10" max="400" required')}${field('fiberGoal', 'Fiber goal, g', s.fiberGoal, 'type="number" min="5" max="100" required')}</div>
    <label>Your half-years, one per line<textarea id="set-terms" name="terms" rows="4" required>${esc(s.terms.join('\n'))}</textarea></label>
    <button class="btn pink">Save settings</button></form>
  <section class="card form"><h2>Your data</h2>
    <p>${canSave ? 'Everything you enter is saved in this browser, on this device only. Use a backup to take it to another one.' : 'This browser does not allow saving, so your entries disappear when you close the page.'}</p>
    ${button('backup', 'Make a backup', { cls: 'btn pale' })}
    ${ui.backup ? `<label>Your backup. Copy all of it and keep it safe<textarea id="backup-text" rows="5" readonly>${esc(ui.backup)}</textarea></label>` : ''}
    <form class="form" data-form="restore"><label>Load a backup by pasting it here<textarea id="restore-text" name="text" rows="3" required></textarea></label><button class="small">Load backup</button></form>
    ${button('start-empty', 'Delete everything', { cls: 'small danger' })}</section></div>`;
}
