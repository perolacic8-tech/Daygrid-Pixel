// Keeps the entries the same on all devices of one person. Only works when Daygrid runs inside Claude,
// where data/users/<id> can be read by nobody else.
import * as S from './store.js';
import { changes, flatten, merge, readDocs, unflatten } from './merge.js';

const BASE = 'daygrid-shared';
const SETTLE_MS = 6000;
let col = null;
let uid = '';
let shared = null; // The last confirmed copy: { entries, at, docs }
let base = new Map();
let state = globalThis.claude?.use ? 'connecting' : 'off';
let tell = () => {};
export const syncState = () => state;

function setState(next) {
  if (next === state) return;
  state = next;
  tell();
}

function loadBase() {
  try {
    const saved = JSON.parse(localStorage.getItem(BASE));
    if (saved?.uid === uid) base = new Map(saved.entries);
  } catch { /* keep the one in memory */ }
}
function saveBase() {
  try {
    localStorage.setItem(BASE, JSON.stringify({ uid, entries: [...base] }));
  } catch { /* memory is enough until the page closes */ }
}

// What this page wrote a moment ago, and what was there before. An older copy that arrives late must not undo it.
const fresh = new Map();
const pause = (ms) => new Promise((resolve) => { setTimeout(resolve, ms); });
let waiting = null;
let writing = false;
let again = 0;

function receive(snap) {
  if (snap.metadata.fromCache || snap.metadata.hasPendingWrites) return;
  waiting = snap;
  settle();
}

function settle() {
  if (!waiting || writing) return;
  // An open form still belongs to the old entries.
  if (document.querySelector('dialog[open]')) {
    setTimeout(settle, 1000);
    return;
  }
  S.savePending();
  const docs = waiting.docs.map((d) => [d.id, d.data()]);
  waiting = null;
  loadBase();
  const data = S.getData();
  const mine = flatten(data);
  const read = readDocs(docs, mine);
  const late = [...fresh].filter(([key, f]) => Date.now() - f.time < SETTLE_MS && read.entries.get(key) !== f.text && f.old.has(read.entries.get(key)));
  if (late.length) {
    clearTimeout(again);
    again = setTimeout(() => col.get().then(receive, () => {}), SETTLE_MS);
    return;
  }
  shared = { ...read, docs: new Set(docs.map(([id]) => id)) };
  // Sample entries never leave the device, and make room as soon as there are real ones.
  if (data.sample) {
    if (read.entries.size) S.adopt(unflatten(S.emptyData(), read.entries));
  } else {
    // A completely empty shared copy is a new one, not a wish to delete everything here.
    const copies = [];
    const next = merge(mine, docs.length ? base : new Map(), read.entries, (note) => copies.push(note));
    for (const note of copies) {
      const id = S.newId();
      next.set(`notes/${id}`, JSON.stringify({ ...note, id, title: `${note.title.slice(0, 160)} (from another device)`.trim() }));
    }
    const same = next.size === mine.size && [...next].every(([key, text]) => mine.get(key) === text);
    if (!same) S.adopt(unflatten(data, next));
  }
  base = new Map(read.entries);
  saveBase();
  setState('on');
  push();
}

let retry = 0;
let timer = 0;
async function push() {
  clearTimeout(timer);
  if (writing || !shared || S.getData().sample) return;
  writing = true;
  let failed = null;
  try {
    for (;;) {
      if (S.getData().sample) break;
      const [next] = changes(flatten(S.getData()), base, shared.at);
      if (!next) break;
      await write(...next);
    }
    retry = 0;
  } catch (error) {
    failed = error;
  }
  writing = false;
  if (failed) {
    console.warn('Entries could not be shared', failed);
    const passing = ['unavailable', 'resource_exhausted'].includes(failed.code) || !failed.code;
    setState(passing ? 'waiting' : 'failed');
    if (passing) {
      retry += 1;
      timer = setTimeout(push, Math.min(60000, 4000 * 2 ** retry) * (0.8 + Math.random() * 0.4));
    }
  } else if (!waiting) setState('on');
  settle();
}

async function write(id, patch) {
  const doc = col.doc(id);
  const list = id.split('-')[0];
  const keys = Object.entries(patch).map(([item, text]) => [`${list}/${item}`, text]);
  if (!shared.docs.has(id)) {
    // Another device may have made it in the meantime, and set would replace what is in it.
    const there = await doc.get();
    if (!there.exists) await doc.set({ items: patch });
    else await doc.update({ items: patch });
    shared.docs.add(id);
  } else await doc.update({ items: patch });
  for (const [key, text] of keys) {
    const places = (shared.at.get(key) ?? []).filter((d) => d !== id);
    if (text !== null) places.push(id);
    if (places.length) shared.at.set(key, places);
    else shared.at.delete(key);
    if (text !== null || !places.length) {
      const last = fresh.get(key);
      const old = last && Date.now() - last.time < SETTLE_MS ? last.old.add(last.text) : new Set();
      fresh.set(key, { text: text ?? undefined, old: old.add(base.get(key)), time: Date.now() });
    }
    if (text !== null) base.set(key, text);
    else if (!places.length) base.delete(key);
  }
  saveBase();
}

export async function startSync(onState) {
  tell = onState;
  if (state === 'off') return;
  try {
    const [db, user] = await Promise.all([claude.use('db'), claude.use('user')]);
    uid = (await user?.id()) ?? '';
    if (!db || !uid) return setState('off');
    col = db.collection(`data/users/${uid}`);
  } catch (error) {
    console.warn('Sharing between devices is not available', error);
    return setState('off');
  }
  loadBase();
  // Samples mean that this browser lost its entries or never had any. That must not count as deleting them.
  if (S.getData().sample) {
    base = new Map();
    saveBase();
  }
  setTimeout(() => { if (!shared) setState('waiting'); }, 10000);
  col.onSnapshot(receive, (error) => {
    console.warn('Sharing between devices stopped', error);
    shared = null;
    setState('failed');
  });
  // Several quick changes are written together.
  S.onChange(() => {
    if (!shared || writing) return;
    clearTimeout(timer);
    timer = setTimeout(push, 1200);
  });
  addEventListener('online', () => { if (state === 'waiting') push(); });
  document.addEventListener('visibilitychange', () => {
    if (!document.hidden) return;
    S.savePending();
    push();
  });
}
