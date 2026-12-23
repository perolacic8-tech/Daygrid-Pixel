// Compares this device with the shared copy, entry by entry. Every entry has a key such as "meals/abc",
// and its value is kept as text, so that two versions are the same only if everything in them is.
import { dayToInput } from './dates.js';

const LISTS = ['plan', 'subjects', 'grades', 'meals', 'notes'];

export function flatten(data) {
  const entries = new Map();
  for (const [name, value] of Object.entries(data.settings)) entries.set(`settings/${name}`, JSON.stringify(value));
  for (const list of LISTS) for (const item of data[list]) entries.set(`${list}/${item.id}`, JSON.stringify(item));
  return entries;
}

export function unflatten(data, entries) {
  const next = { ...data, settings: { ...data.settings } };
  const added = Object.fromEntries(LISTS.map((list) => [list, []]));
  const known = new Set(LISTS.flatMap((list) => data[list].map((item) => `${list}/${item.id}`)));
  for (const [key, text] of entries) {
    const [list, id] = split(key);
    if (list === 'settings') next.settings[id] = JSON.parse(text);
    else if (!known.has(key)) added[list].push(JSON.parse(text));
  }
  // Ids end with the time they were made, so new entries line up in the order they were entered.
  const madeAt = (item) => parseInt(String(item.id).slice(8), 36) || 0;
  for (const list of LISTS) {
    const kept = data[list].filter((item) => entries.has(`${list}/${item.id}`)).map((item) => JSON.parse(entries.get(`${list}/${item.id}`)));
    next[list] = [...kept, ...added[list].sort((a, b) => madeAt(a) - madeAt(b))];
  }
  return next;
}

const split = (key) => [key.slice(0, key.indexOf('/')), key.slice(key.indexOf('/') + 1)];

// Many small entries share one document. Food, plans and grades get one per month, so none grows without end.
export function docFor(key, text) {
  const [list] = split(key);
  if (list === 'settings' || list === 'subjects') return list;
  // Pages can be long, so each has its own document.
  if (list === 'notes') return `notes-${split(key)[1]}`;
  return `${list}-${dayToInput(JSON.parse(text).day).slice(0, 7)}`;
}

// docs: [[document id, { items: { id: text or null } }]]. "at" says in which documents an entry was found.
export function readDocs(docs, mine = new Map()) {
  const entries = new Map();
  const at = new Map();
  for (const [doc, body] of docs) {
    const [list] = doc.split('-');
    if (list !== 'settings' && !LISTS.includes(list)) continue;
    for (const [id, text] of Object.entries(body?.items ?? {})) {
      if (typeof text !== 'string') continue;
      const key = `${list}/${id}`;
      // An entry that is just moving to another month can be in two documents for a moment.
      if (!at.has(key) || text === mine.get(key)) entries.set(key, text);
      at.set(key, [...(at.get(key) ?? []), doc]);
    }
  }
  return { entries, at };
}

// base is what this device last saw in the shared copy. What changed here since then stays, the rest comes from there.
// If a page was changed on two devices, copy gets the version that would be lost.
export function merge(mine, base, shared, copy) {
  const result = new Map();
  for (const key of new Set([...mine.keys(), ...shared.keys()])) {
    const changedHere = base.has(key) ? mine.get(key) !== base.get(key) : !shared.has(key);
    const text = changedHere || (key.startsWith('settings/') && !shared.has(key)) ? mine.get(key) : shared.get(key);
    if (text !== undefined) result.set(key, text);
    const theirs = shared.get(key);
    if (copy && key.startsWith('notes/') && changedHere && text && theirs && theirs !== text && theirs !== base.get(key)) copy(JSON.parse(theirs));
  }
  return result;
}

// What has to be written so that the shared copy matches this device: Map of document id to { id: text or null }.
export function changes(mine, base, at) {
  const docs = new Map();
  const write = (doc, key, text) => docs.set(doc, { ...docs.get(doc), [split(key)[1]]: text });
  for (const [key, text] of mine) {
    const home = docFor(key, text);
    if (base.get(key) !== text || !at.get(key)?.includes(home)) write(home, key, text);
  }
  for (const [key, places] of at) {
    if (key.startsWith('settings/')) continue;
    const home = mine.has(key) ? docFor(key, mine.get(key)) : null;
    for (const doc of places) if (doc !== home) write(doc, key, null);
  }
  // New places first, so that an entry is never missing while it moves.
  const adds = (patch) => Object.values(patch).some((text) => text !== null);
  return new Map([...docs].sort(([, a], [, b]) => adds(b) - adds(a)));
}
