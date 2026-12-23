// Grades in points, 0 to 15. How much each subject, part and grade counts is up to the person.

export const PASS = 5;
export const MAX = 15;

export function mean(pairs) {
  const total = pairs.reduce((sum, [, w]) => sum + w, 0);
  return total > 0 ? pairs.reduce((sum, [v, w]) => sum + v * w, 0) / total : null;
}

// A subject has parts such as "Written" and "Oral", each with a share. The grades of a part are
// averaged first, then the parts are combined. A part without grades does not count yet.
export function termAverage(subject, term, grades) {
  const own = grades.filter((g) => g.subjectId === subject.id && g.term === term && g.weight > 0);
  const average = (list) => mean(list.map((g) => [g.points, g.weight]));
  const counted = subject.parts
    .map((part) => [average(own.filter((g) => g.partId === part.id)), part.share])
    .filter(([value, share]) => value != null && share > 0);
  // Grades whose part was deleted: better a plain average than no result.
  if (!counted.length && !subject.parts.some((p) => own.some((g) => g.partId === p.id))) return average(own);
  return mean(counted);
}

// What counts for a half-year: the points from the report if entered, else the rounded average.
export function termPoints(subject, term, grades) {
  const reported = subject.reports[term];
  if (reported != null) return { points: reported, final: true };
  const average = termAverage(subject, term, grades);
  return { points: average == null ? null : Math.round(average + 1e-9), final: false };
}

export function overall(subjects, grades, terms) {
  const results = subjects.filter((s) => s.weight > 0).flatMap((subject) =>
    terms.map((term) => ({ subject, term, ...termPoints(subject, term, grades) })).filter((r) => r.points != null));
  return {
    average: mean(results.map((r) => [r.points, r.subject.weight])),
    below: results.filter((r) => r.points < PASS),
  };
}

// Average points as a 1.0 to 4.0 grade: 17/3 minus total points / 180, where 15 on average is 900.
// It is cut after one decimal, never rounded, and 1.0 is the best.
export function finalGrade(average) {
  if (average < PASS) return null;
  return Math.max(1, Math.floor(((17 - average) / 3) * 10 + 1e-9) / 10);
}

export const averageWith = (subject, term, grades, partId, points, weight = 1) =>
  termAverage(subject, term, [...grades, { subjectId: subject.id, term, partId, points, weight }]);

// Fewest points in the next grade that bring the half-year to the target, or null if 15 is not enough.
export function pointsNeeded(subject, term, grades, partId, weight = 1) {
  for (let points = 0; points <= MAX; points++) {
    const next = averageWith(subject, term, grades, partId, points, weight);
    if (next != null && Math.round(next + 1e-9) >= subject.target) return points;
  }
  return null;
}

// 15 to 13 is a 1, 12 to 10 a 2, and so on.
export const schoolGrade = (points) =>
  points <= 0 ? '6' : `${6 - Math.ceil(points / 3)}${['+', '', '-'][(15 - points) % 3]}`;
