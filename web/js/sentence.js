// Reads sentences like "Tomorrow 4pm gym, then 45 min maths" or "Ate 2 eggs", in English and German.
import { isoWeekday } from './dates.js';
import { findFoods, portion } from './food.js';

const WEEKDAYS = [
  ['montag', 'monday', 'mon', 'mo'], ['dienstag', 'tuesday', 'tue', 'di'], ['mittwoch', 'wednesday', 'wed', 'mi'],
  ['donnerstag', 'thursday', 'thu', 'do'], ['freitag', 'friday', 'fri', 'fr'],
  ['samstag', 'sonnabend', 'saturday', 'sat', 'sa'], ['sonntag', 'sunday', 'sun', 'so'],
];
// Short forms such as "do" or "so" are ordinary words too, so only names of three letters or more count.
const WEEKDAY_PATTERN = WEEKDAYS.flat().filter((w) => w.length > 2).join('|');
const B = '(?<![\\p{L}\\d])';
const E = '(?![\\p{L}\\d])';
const re = (body) => new RegExp(`${B}(?:${body})${E}`, 'iu');

const DAY_WORDS = [[/übermorgen|uebermorgen|day after tomorrow/, 2], [/heute|today|tonight/, 0], [/morgen|tomorrow/, 1]];
const EATING = re('ate|eaten|eat|drank|gegessen|aß|getrunken|gefrühstückt');
const FILLER = re('i|have|had|just|for|breakfast|lunch|dinner|today|ich|habe|hab|gerade|zum|frühstück|mittagessen|abendessen|heute');

// "I ate 2 eggs and 80 g oats" or "Döner 700 kcal". Returns null when the text is not about food.
function readMeals(part, today) {
  const kcal = part.match(/(\d{1,5})\s*k?cal(?:ories|orien)?(?!\p{L})/iu);
  if (!kcal && !EATING.test(part)) return null;
  const clean = (s) => {
    let out = s;
    for (const word of [EATING, FILLER]) out = out.replace(new RegExp(word.source, 'giu'), ' ');
    return out.replace(/\s+/g, ' ').replace(/^(?:an?|some|eine?n?|etwas|with|mit)\s+/i, '').trim();
  };
  if (kcal) {
    const name = clean(part.replace(kcal[0], ' ')) || 'Meal';
    return [{ kind: 'meal', day: today, name: name[0].toUpperCase() + name.slice(1), kcal: Number(kcal[1]), protein: 0, carbs: 0, fat: 0, fiber: 0 }];
  }
  return part.split(/\s+(?:and|und|with|mit)\s+/i).map(clean).filter(Boolean).map((text) => {
    const grams = text.match(/(\d+)\s*(?:g|gramm|grams?|ml)(?!\p{L})/iu);
    const count = !grams && text.match(/(?<!\d)(\d{1,2})(?:\s*x)?(?!\d)/);
    const name = text.replace(grams?.[0] ?? count?.[0] ?? '', '').replace(/\s+/g, ' ').replace(/^(?:(?:of|an?|eine?n?)\s+)+/i, '').trim();
    const food = findFoods(name)[0];
    if (!food) return { kind: 'unknown-meal', day: today, name };
    return { kind: 'meal', day: today, ...portion(food, grams ? Number(grams[1]) : food.grams * (count ? Number(count[1]) : 1)) };
  });
}

const EXAM = re('exam|test|quiz|klausur|schulaufgabe|klassenarbeit|prüfung|ex|schularbeit');

function toMinutes(h, m, suffix, afternoonHint) {
  let hour = Number(h);
  if (/p/i.test(suffix ?? '') && hour < 12) hour += 12;
  if (/a/i.test(suffix ?? '') && hour === 12) hour = 0;
  if (!suffix && afternoonHint && hour < 12) hour += 12;
  const min = hour * 60 + Number(m ?? 0);
  return min < 1440 && Number(m ?? 0) < 60 ? min : null;
}

export function readSentence(text, { today }) {
  const parts = text
    .split(/\s*(?:[;\n]|,(?!\d)|(?<![\p{L}])(?=(?:and then|und dann|danach|then|afterwards|anschließend)(?![\p{L}])))\s*/iu)
    .filter((p) => /[\p{L}\d]/u.test(p));
  const items = [];
  let day = null;
  let previousEnd = null;

  for (const part of parts) {
    const meals = readMeals(part, today);
    if (meals) {
      items.push(...meals);
      continue;
    }
    let rest = ` ${part} `;
    const take = (regex) => {
      const m = rest.match(regex);
      if (m) rest = `${rest.slice(0, m.index)} ${rest.slice(m.index + m[0].length)}`;
      return m;
    };
    const chained = !!take(re('and then|und dann|danach|then|afterwards|anschließend'));
    const evening = !!take(re('tonight|heute abend|in the evening|am abend|abends?|this evening'));
    if (evening && /tonight|heute abend|this evening/i.test(part)) day = today;
    const afternoon = evening || !!take(re('in the afternoon|this afternoon|am nachmittag|nachmittags?'));
    take(re('in the morning|this morning|am morgen|früh|vormittags?|am vormittag'));

    // "by Friday" and "bis Freitag" set a deadline, "Friday" alone sets the day.
    const deadline = /(?<!\p{L})(?:by|due|until|bis|before|vor)\s+(?:zum\s+|on\s+|next\s+|nächsten\s+)?(?=(?:\p{L}{3,}))/iu;
    let isDeadline = false;
    let ownDay = null;
    const dayMatch = rest.match(re(`übermorgen|uebermorgen|day after tomorrow|heute|today|morgen|tomorrow|${WEEKDAY_PATTERN}`));
    if (dayMatch) {
      const word = dayMatch[0].toLowerCase();
      const before = rest.slice(0, dayMatch.index + dayMatch[0].length).match(new RegExp(`${deadline.source}\\p{L}+(?: \\p{L}+)*$`, 'iu'));
      isDeadline = !!before && /^(?:by|due|until|bis|before|vor)\s+(?:zum |on |next |nächsten )?\S+(?: after tomorrow)?$/i.test(before[0].trim());
      const relative = DAY_WORDS.find(([r]) => r.test(word));
      if (relative) ownDay = today + relative[1];
      else {
        const weekday = WEEKDAYS.findIndex((names) => names.includes(word)) + 1;
        ownDay = today + ((weekday - isoWeekday(today) + 7) % 7 || 7);
      }
      if (isDeadline) rest = rest.replace(before[0], ' ');
      else {
        rest = rest.replace(new RegExp(`(?:(?<!\\p{L})(?:on|am|next|nächsten|this|diesen)\\s+)?${dayMatch[0]}`, 'iu'), ' ');
        day = ownDay;
      }
    }

    let start = null;
    let end = null;
    const T = '(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)?';
    const range = take(new RegExp(`${B}(?:from |von )?${T}\\s*(?:uhr)?\\s*(?:-|–|to|bis|until)\\s*${T}\\s*(?:uhr)?${E}(?!\\s*(?:min|h${E}|hours?|stunden?))`, 'iu'));
    if (range) {
      const suffixEnd = range[6];
      end = toMinutes(range[4], range[5], suffixEnd, afternoon);
      start = toMinutes(range[1], range[2], range[3] ?? suffixEnd, afternoon);
      if (start != null && end != null && start >= end && !range[3] && suffixEnd) start -= 720;
      if (end != null && start != null && end <= start) end = null;
    } else {
      const half = take(re('(?:um )?halb (\\d{1,2})'));
      const clock =
        !half &&
        (take(new RegExp(`${B}(?:at |um |ab |gegen )?(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)${E}`, 'iu')) ||
          take(new RegExp(`${B}(?:at |um |ab |gegen )?(\\d{1,2})(?:[:.](\\d{2}))?()\\s*uhr(?:\\s*(\\d{2}))?${E}`, 'iu')) ||
          take(new RegExp(`${B}(?:at |um |ab |gegen )?(\\d{1,2}):(\\d{2})()${E}`, 'iu')) ||
          take(new RegExp(`${B}(?:at|um|ab|gegen) (\\d{1,2})()()${E}(?!\\s*(?:min|h${E}|hours?|stunden?))`, 'iu')));
      if (half) start = toMinutes(Number(half[1]) - 1, 30, null, afternoon || Number(half[1]) < 8);
      // A bare "at 5" almost always means the afternoon.
      else if (clock) {
        const bare = !clock[3] && !clock[2] && !/uhr/i.test(clock[0]) && Number(clock[1]) < 8;
        start = toMinutes(clock[1], clock[2] || clock[4] || 0, clock[3], afternoon || bare);
      }
    }

    let duration = null;
    const hours = take(new RegExp(`${B}(?:for |für )?(\\d+(?:[.,]\\d+)?)\\s*(?:h|hours?|hrs?|stunden?|std)(?:\\s*(?:and |und )?(\\d{1,2})\\s*(?:m|min|minutes?|minuten?)?)?${E}`, 'iu'));
    if (hours) duration = Math.round(Number(hours[1].replace(',', '.')) * 60) + Number(hours[2] ?? 0);
    else {
      const minutes = take(new RegExp(`${B}(?:for |für )?(\\d{1,3})\\s*(?:m|mins?|minutes?|minuten?)${E}`, 'iu'));
      if (minutes) duration = Number(minutes[1]);
      else if (take(re('(?:for |für )?(?:an hour|eine stunde)'))) duration = 60;
      else if (take(re('(?:for |für )?(?:half an hour|eine halbe stunde)'))) duration = 30;
    }
    if (duration != null) duration = Math.min(Math.max(duration, 5), 720);

    let title = rest
      .replace(/\s+/g, ' ')
      .replace(/^[\s.\-–:]+|[\s.\-–:!]+$/g, '')
      .replace(/^(?:(?:i have|i need to|i want to|i must|ich habe|ich muss|ich will|add|have|and|und|to|a|an|ein|eine|einen)\s+)+/i, '')
      .replace(/\s+(?:at|on|for|um|am|für|and|und|from|von)$/i, '')
      .trim();
    if (!title && start != null) title = 'Busy';
    if (!title) continue;
    title = title[0].toUpperCase() + title.slice(1);

    let durationMin = duration;
    if (start == null && chained && previousEnd != null) start = previousEnd;
    const itemDay = ownDay ?? day ?? today;
    if (isDeadline) start = null;
    if (start != null) {
      durationMin = Math.min((end ?? start + (duration ?? 60)) - start, 1439 - start);
      day = itemDay;
      previousEnd = start + durationMin;
    }
    items.push({ kind: 'plan', title, day: itemDay, startMin: start, durationMin, due: isDeadline, exam: EXAM.test(part) });
  }
  return items;
}
