import test from 'node:test';
import assert from 'node:assert/strict';
import * as D from '../js/dates.js';
import * as F from '../js/food.js';
import * as G from '../js/grades.js';
import { readGames, gameDate, pickGames, TEAMS } from '../js/live.js';
import { buildPrompt, readAnswer } from '../js/ai.js';
import { readSentence } from '../js/sentence.js';

const MON = 20808; // Monday, 21 December 2026
const read = (s) => readSentence(s, { today: MON });
const near = (a, b, d = 1e-9) => assert.ok(Math.abs(a - b) <= d, `${a} is not ${b}`);

test('dates', () => {
  assert.equal(D.toDay(new Date(2026, 11, 21, 23, 59)), MON);
  assert.equal(D.isoWeekday(MON), 1);
  assert.equal(D.mondayOf(MON + 6), MON);
  assert.equal(D.inputToDay(D.dayToInput(MON)), MON);
  assert.equal(D.formatDuration(90), '1 h 30 min');
  assert.equal(D.formatDuration(60), '1 h');
});

const maths = { id: 'm', weight: 2, target: 12, parts: [{ id: 'w', name: 'Written', share: 50 }, { id: 'o', name: 'Oral', share: 50 }], reports: {} };
const g = (points, partId, weight = 1, term = 'Q1') => ({ subjectId: 'm', term, points, partId, weight });
const TERMS = ['Q1', 'Q2'];

test('half-year average weighs parts, not single grades', () => {
  near(G.termAverage(maths, 'Q1', [g(10, 'w'), g(12, 'o'), g(14, 'o')]), 11.5);
  near(G.termAverage(maths, 'Q1', [g(10, 'w')]), 10);
  near(G.termAverage(maths, 'Q1', [g(9, 'w', 2), g(12, 'w')]), 10);
  assert.equal(G.termAverage(maths, 'Q2', [g(10, 'w')]), null);
  near(G.termAverage(maths, 'Q1', [g(0, 'w')]), 0);
});

test('report points win over the calculated ones, half points round up', () => {
  const grades = [g(10, 'w'), g(11, 'o')];
  assert.deepEqual(G.termPoints(maths, 'Q1', grades), { points: 11, final: false });
  assert.deepEqual(G.termPoints({ ...maths, reports: { Q1: 9 } }, 'Q1', grades), { points: 9, final: true });
  assert.deepEqual(G.termPoints({ ...maths, reports: { Q1: 0 } }, 'Q1', grades), { points: 0, final: true });
});

test('Abitur grade follows the official table', () => {
  // Total points and the grade they give: 823 is a 1.0, 822 a 1.1, 660 a 2.0, 300 a 4.0.
  for (const [total, grade] of [[900, 1], [823, 1], [822, 1.1], [660, 2], [480, 3], [318, 3.9], [301, 3.9], [300, 4]]) {
    assert.equal(G.finalGrade(total / 60), grade, `${total}`);
  }
  assert.equal(G.finalGrade(4.9), null);
});

test('subjects count as much as the person decides, down to nothing', () => {
  const art = { ...maths, id: 'a', weight: 1, reports: { Q1: 4 } };
  const strong = { ...maths, reports: { Q1: 13 } };
  const result = G.overall([strong, art], [], TERMS);
  near(result.average, 10);
  assert.equal(result.below.length, 1);
  near(G.overall([strong, { ...art, weight: 0 }], [], TERMS).average, 13);
});

test('grades and parts can be switched off, and grades of a deleted part still count', () => {
  near(G.termAverage(maths, 'Q1', [g(10, 'w'), g(2, 'w', 0)]), 10);
  const writtenOnly = { ...maths, parts: [{ id: 'w', name: 'Written', share: 100 }, { id: 'o', name: 'Oral', share: 0 }] };
  near(G.termAverage(writtenOnly, 'Q1', [g(10, 'w'), g(2, 'o')]), 10);
  near(G.termAverage(maths, 'Q1', [g(10, 'gone'), g(12, 'gone')]), 11);
});

test('points needed really reach the target', () => {
  const grades = [g(11, 'w'), g(12, 'o')];
  assert.equal(G.pointsNeeded({ ...maths, target: 13 }, 'Q1', grades, 'w'), 15);
  assert.equal(G.pointsNeeded({ ...maths, target: 15 }, 'Q1', grades, 'w'), null);
});

test('school grades', () => {
  assert.deepEqual([15, 14, 13, 12, 11, 10, 5, 4, 1, 0].map(G.schoolGrade), ['1+', '1', '1-', '2+', '2', '2-', '4', '4-', '5-', '6']);
});

test('food: portions, totals and balance', () => {
  assert.equal(F.portion(F.findFoods('Ei')[0], 120).kcal, 172);
  assert.equal(F.findFoods('banane')[0].name, 'Banana');
  assert.equal(F.findFoods('eis')[0].name, 'Ice cream');
  const meals = [{ day: 1, kcal: 1500, protein: 50 }, { day: 1, kcal: 300 }];
  assert.deepEqual(F.balances(meals, 2000, [1, 2]).map((b) => b.balance), [-200, null]);
});

test('every food in the table adds up', () => {
  for (const { name, per100: p, grams } of F.FOODS) {
    assert.ok(grams > 0 && Object.values(p).every(Number.isFinite), name);
    const fromParts = p.protein * 4 + p.carbs * 4 + p.fat * 9 + p.fiber * 2;
    assert.ok(Math.abs(fromParts - p.kcal) <= Math.max(15, p.kcal * 0.12), `${name}: ${p.kcal} kcal, parts give ${fromParts}`);
  }
});

test('daily need', () => {
  assert.equal(F.dailyNeed({ age: 30, height: 180, weight: 80, sex: 'male', activity: 'low' }), 2140);
  const teen = { age: 17, height: 178, weight: 70, activity: 'some' };
  assert.equal(F.dailyNeed({ ...teen, sex: 'male' }), 2990);
  assert.ok(F.dailyNeed({ ...teen, sex: 'female' }) < F.dailyNeed({ ...teen, sex: 'other' }));
});

const plans = [
  ['Tomorrow 4pm Gym, then 45 min Maths', [['Gym', 1, 960, 60], ['Maths', 1, 1020, 45]]],
  ['Morgen 16 Uhr Gym, danach 45 Min Mathe lernen', [['Gym', 1, 960, 60], ['Mathe lernen', 1, 1020, 45]]],
  ['Heute 18:30 Training und dann 20 Min duschen', [['Training', 0, 1110, 60], ['Duschen', 0, 1170, 20]]],
  ['Freitag von 14 bis 16 Uhr Geburtstag', [['Geburtstag', 4, 840, 120]]],
  ['Dinner with Sam from 6 to 8pm on Wednesday', [['Dinner with Sam', 2, 1080, 120]]],
  ['Übermorgen halb 5 Zahnarzt', [['Zahnarzt', 2, 990, 60]]],
  ['Football at 5 for 1.5 hours', [['Football', 0, 1020, 90]]],
  ['11-1pm brunch', [['Brunch', 0, 660, 120]]],
  ['Monday 10am dentist', [['Dentist', 7, 600, 60]]],
  ['Essay by Friday 2h, buy milk', [['Essay', 4, null, 120], ['Buy milk', 0, null, null]]],
  ['Montag Zimmer aufräumen', [['Zimmer aufräumen', 7, null, null]]],
  ['Tonight at 8 movie', [['Movie', 0, 1200, 60]]],
];
for (const [sentence, expected] of plans) {
  test(`reads: ${sentence}`, () => {
    assert.deepEqual(read(sentence).map((i) => [i.title, i.day - MON, i.startMin, i.durationMin]), expected);
  });
}

test('deadlines, exams and nonsense', () => {
  assert.deepEqual([read('Referat bis Donnerstag')[0]].map((i) => [i.title, i.day - MON, i.due]), [['Referat', 3, true]]);
  assert.equal(read('Mathe Klausur Donnerstag 9 Uhr')[0].exam, true);
  assert.deepEqual(read('  ,, '), []);
  assert.equal(read('Gym 25:99').length, 1);
});

test('reads food', () => {
  const list = (s) => read(s).map((m) => [m.kind, m.name, m.kcal]);
  assert.deepEqual(list('I ate 2 eggs and 80g oats'), [['meal', 'Egg, 120 g', 172], ['meal', 'Oats, 80 g', 296]]);
  assert.deepEqual(list('Ich habe 2 Eier und einen Apfel gegessen'), [['meal', 'Egg, 120 g', 172], ['meal', 'Apple, 150 g', 81]]);
  assert.deepEqual(list('Döner 700 kcal'), [['meal', 'Döner', 700]]);
  assert.deepEqual(list('ate a zorbfruit'), [['unknown-meal', 'zorbfruit', undefined]]);
});

test('reads games from the team page and from the scoreboard', () => {
  const event = (id, date, state, score, record) => ({
    id, date, status: { type: { state, shortDetail: 'Final' } },
    competitions: [{ competitors: [['home', '17', 'BKN'], ['away', '27', 'WSH']].map(([homeAway, team, abbreviation]) => ({ homeAway, score, ...record, team: { id: team, abbreviation, displayName: abbreviation } })) }],
  });
  const games = readGames({ events: [
    event('1', '2026-12-20T20:00Z', 'post', { value: 101 }, { record: [{ displayValue: '10-18' }] }),
    event('2', '2026-12-18T20:00Z', 'post', '99', { records: [{ summary: '9-18' }] }),
    event('3', '2026-12-23T20:00Z', 'pre'), event('4', '2026-12-01T20:00Z', 'pre'),
  ] });
  assert.deepEqual([games[0].home.score, games[0].home.record, games[1].away.score, games[1].away.record], [101, '10-18', 99, '9-18']);
  const picked = pickGames(games, Date.parse('2026-12-21T22:00Z'));
  assert.deepEqual([picked.results.map((x) => x.id), picked.next.map((x) => x.id)], [['1', '2'], ['3']]);
  assert.deepEqual(readGames({}), []);
  assert.equal(gameDate(Date.parse('2026-12-22T03:00Z')), '20261221');
  assert.equal(new Set(TEAMS.map((x) => x.id)).size, 30);
});

test('the bar without AI: food with typing mistakes, amounts and grades', () => {
  const subjects = [{ id: 'x', name: 'Mathe', parts: [{ id: 'w', name: 'Schriftlich' }, { id: 'o', name: 'M\u00fcndlich' }] }];
  const bar = (s) => readSentence(s, { today: MON, subjects }).map((i) => [i.kind, i.name ?? i.title ?? '', i.kcal ?? i.points ?? null]);
  assert.deepEqual(bar('chicken breist two'), [['meal', 'Chicken breast, 300 g', 474]]);
  assert.deepEqual(bar('zwei Eier, 150g reis'), [['meal', 'Egg, 120 g', 172], ['meal', 'Rice, cooked, 150 g', 195]]);
  assert.deepEqual(bar('buy milk'), [['plan', 'Buy milk', null]]);
  assert.deepEqual(readSentence('Mathe 12 Punkte m\u00fcndlich', { today: MON, subjects }).map((i) => [i.kind, i.partId, i.points]), [['grade', 'o', 12]]);
  for (const s of ['Mathe lernen', 'kochen', 'Training', 'Gym', 'Friseur', 'Party']) assert.equal(bar(s)[0][0], 'plan', s);
});

test('answers from Claude are checked before they are used', () => {
  const context = { now: { day: MON, min: 600 }, subjects: [{ id: 'x', name: 'Mathe', parts: [{ id: 'w', name: 'Written' }] }] };
  const items = (...list) => readAnswer({ items: list }, context).items;
  assert.deepEqual(items({ type: 'meal', food: 'chicken breast', name: 'x', grams: 300, kcal: 1 })[0].kcal, 474);
  assert.deepEqual(items({ type: 'meal', food: null, name: 'Raclette', grams: 400, kcal: 900.4, protein: '40', day: '2027-01-01' })[0],
    { kind: 'meal', day: MON, name: 'Raclette, 400 g', kcal: 900, estimated: true, protein: 40, carbs: 0, fat: 0, fiber: 0 });
  assert.deepEqual(items({ type: 'plan', title: 'Gym', day: '2026-12-22', start: '18:00' })[0],
    { kind: 'plan', title: 'Gym', day: MON + 1, startMin: 1080, durationMin: 60, exam: false, due: false });
  assert.equal(items({ type: 'plan', title: 'Gym', day: 'soon', start: '99:00' })[0].startMin, null);
  assert.equal(items({ type: 'grade', subject: 'mathe', part: null, points: 12 })[0].partId, 'w');
  assert.deepEqual(items({ type: 'grade', subject: 'mathe', points: 16 }, { type: 'grade', subject: 'Latin', points: 3 }, { type: 'hack' }, null), []);
  assert.deepEqual(readAnswer(null, context), { items: [], say: '' });
  assert.ok(buildPrompt('x"y', context).endsWith('"x\\"y"'));
});
