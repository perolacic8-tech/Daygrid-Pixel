// The notes page. Unlike the other pages it is not drawn again after every change, because the editor has to stay as it is.
import * as S from './store.js';
import { esc, iconButton, sampleNote } from './views.js';
import { icon } from './icons.js';
import { openForm } from './forms.js';
import { askClaude, hasAi } from './ai.js';
import { buildQuestion, childrenOf, noteTitle, pathOf, searchNotes, textDoc, withInside } from './notetext.js';
import { syncState } from './sync.js';

const $ = (id) => document.getElementById(id);
const SAVE_MS = 1000;
// One entry has to fit into one shared document of 256 KB, where quotes take double space.
const MAX_BYTES = 230000;
const EMOJI = ['📝', '📚', '🎓', '📐', '🔬', '💻', '🏀', '🏋️', '🍔', '🎬', '🎮', '🎵', '💡', '🎯', '📅', '✅', '💰', '✈️', '🏠', '🎁', '❤️', '⭐', '🔥', '🌙'];

let toast = () => {};
let open = false;
let id = null;
let editor = null;
let seen = ''; // The text the editor and the title last loaded or saved
let dirty = false;
let timer = 0;
let focusTitle = false;
let slash = null;
let load = null;
let chat = [];
let asking = null;
const folded = new Set();

const notes = () => S.getData().notes;
const current = () => notes().find((n) => n.id === id);
const textOf = (n) => JSON.stringify([n.title, n.doc]);
const newNote = (fields) => ({ id: S.newId(), parent: null, icon: '', title: '', doc: null, at: Date.now(), ...fields });
export const noteFromText = (title, text) => newNote({ title, doc: text ? textDoc(text) : null });

/* ---------- Saving ---------- */

function changed() {
  dirty = true;
  if (!timer) timer = setTimeout(save, SAVE_MS);
}

function save() {
  clearTimeout(timer);
  timer = 0;
  const note = current();
  if (!dirty || !note || !editor) return;
  const next = { ...note, title: $('note-title').value.replace(/\s*\n\s*/g, ' '), doc: editor.getJSON(), at: Date.now() };
  const tooBig = new Blob([JSON.stringify(JSON.stringify(next))]).size > MAX_BYTES;
  $('note-full').hidden = !tooBig;
  if (tooBig) return;
  dirty = false;
  if (textOf(next) === seen) return;
  seen = textOf(next);
  S.write((d) => ({ notes: d.notes.map((n) => (n.id === next.id ? next : n)) }));
}
S.beforeSharing(save);
addEventListener('pagehide', save);
document.addEventListener('visibilitychange', () => { if (document.hidden) save(); });

/* ---------- Drawing ---------- */

const row = (note, inner = '', part = '') => `<li><div class="page-row">
  ${inner ? iconButton('fold-note', folded.has(note.id) ? 'right' : 'down', folded.has(note.id) ? 'Show the pages inside' : 'Hide the pages inside', { id: note.id }) : '<span></span>'}
  <a href="#notes/${esc(note.id)}" ${note.id === id ? 'aria-current="true"' : ''}><span aria-hidden="true">${note.icon ? esc(note.icon) : icon('notes')}</span><b>${esc(noteTitle(note))}</b>${part ? `<small>${esc(part)}</small>` : ''}</a>
  </div>${inner && !folded.has(note.id) ? `<ul>${inner}</ul>` : ''}</li>`;

const tree = (list, parent) => childrenOf(list, parent).map((n) => row(n, tree(list, n.id))).join('');

function drawList() {
  const query = $('note-search').value.trim();
  const list = notes();
  const focused = document.activeElement?.closest('#note-list [data-act], #note-list a');
  const mark = focused && [focused.dataset.act, focused.dataset.id, focused.getAttribute('href')];
  const found = query && searchNotes(list, query);
  $('note-list').innerHTML = found ? found.map(({ note, part }) => row(note, '', part)).join('') || '<li class="empty">No page has these words.</li>'
    : tree(list, null) || '<li class="empty">No pages yet.</li>';
  if (mark) [...$('note-list').querySelectorAll('a, button')].find((e) => e.dataset.act === mark[0] && e.dataset.id === mark[1] && e.getAttribute('href') === mark[2])?.focus();
}

function drawHead(note) {
  const list = notes();
  $('note-path').innerHTML = pathOf(list, note).map((n) => `<a href="#notes/${esc(n.id)}">${esc(noteTitle(n))}</a>`).join('<i>/</i>');
  $('note-icon').innerHTML = note.icon ? esc(note.icon) : icon('notes');
  const inside = childrenOf(list, note.id);
  $('note-inside').innerHTML = inside.map((n) => `<a href="#notes/${esc(n.id)}"><span aria-hidden="true">${n.icon ? esc(n.icon) : icon('notes')}</span>${esc(noteTitle(n))}</a>`).join('');
}

const TOOLS = [
  ['slash', 'plus', 'Add a block'], ['bold', 'bold', 'Bold'], ['italic', 'italic', 'Italic'], ['underline', 'underline', 'Underline'],
  ['strike', 'strike', 'Strike through'], ['code', 'code', 'Code'], ['link', 'link', 'Link'], ['task', 'check', 'To-do'], ['bullet', 'list', 'List'],
];

const frame = () => `<header class="top"><div><h1>Notes</h1><p>Claude can read everything here</p></div>
    <button type="button" class="btn pink short" data-act="new-note">${icon('plus')} New page</button></header>
  ${sampleNote(S.getData(), syncState())}
  <section class="ask" id="note-ask" hidden><form data-form="ask"><span class="orb" aria-hidden="true"></span>
    <input id="ask" name="text" autocomplete="off" maxlength="2000" aria-label="Ask Claude about your notes" placeholder="Ask about your notes">
    <button class="round" aria-label="Ask">${icon('send')}</button></form><div id="note-answer" role="status"></div></section>
  <div class="notes"><section class="card pages"><input id="note-search" type="search" autocomplete="off" aria-label="Search your notes" placeholder="Search"><ul id="note-list"></ul></section>
  <section class="card page" id="note-page">
    <div class="bar"><span><a class="round back" href="#notes" aria-label="All pages">${icon('left')}</a><span id="note-path"></span></span>
      <span><button type="button" class="small" data-act="new-note" data-id="inside">${icon('plus')} Page inside</button>${iconButton('delete-note', 'trash', 'Delete this page')}</span></div>
    <p class="care" id="note-full" role="alert" hidden>This page is full, so your last changes are not saved. Move some of the text to a new page.</p>
    <div class="page-title"><button type="button" id="note-icon" data-act="note-icon" aria-label="Choose a symbol"></button>
      <textarea id="note-title" rows="1" maxlength="200" aria-label="Title" placeholder="Untitled"></textarea></div>
    <div class="tools" id="note-tools" role="toolbar" aria-label="Format">${TOOLS.map(([act, name, label]) => `<button type="button" data-tool="${act}" aria-label="${label}" title="${label}">${icon(name)}</button>`).join('')}</div>
    <div id="note-editor"></div><nav id="note-inside" aria-label="Pages inside this page"></nav></section>
  <section class="card page" id="note-none"><p class="empty">Make your first page and start writing.</p><button type="button" class="btn pale" data-act="new-note">${icon('plus')} New page</button></section></div>
  <div id="slash" role="listbox" aria-label="Blocks" hidden></div>`;

export function showNotes(main, wanted) {
  if (!open) {
    open = true;
    main.innerHTML = frame();
    wire(main);
    drawAnswer();
    load ??= import('./vendor/editor.js').catch((error) => {
      load = null;
      throw error;
    });
    load.then((lib) => { if (open && !editor) start(lib); }, () => {
      if (open) $('note-editor').innerHTML = '<p class="empty">The editor could not be loaded. Check your connection and open this page again.</p>';
    });
  }
  const list = notes();
  const next = list.find((n) => n.id === wanted) ?? [...list].sort((a, b) => b.at - a.at)[0];
  main.querySelector('.notes').classList.toggle('open', list.some((n) => n.id === wanted));
  main.querySelector('.note')?.toggleAttribute('hidden', !S.getData().sample);
  $('note-ask').hidden = !hasAi();
  // Without a wanted page the one already open stays, also when another device changes a different one.
  const stay = !wanted && list.some((n) => n.id === id);
  if (!stay && next?.id !== id) {
    save();
    id = next?.id ?? null;
    dirty = false;
    seen = '';
    closeSlash();
  }
  const note = current();
  $('note-page').hidden = !note;
  $('note-none').hidden = !!note;
  drawList();
  if (!note) return;
  drawHead(note);
  if (!dirty && textOf(note) !== seen) fill(note);
  grow($('note-title'));
  if (focusTitle && wanted === id) {
    focusTitle = false;
    $('note-title').focus();
  }
}

function fill(note) {
  const title = $('note-title');
  title.value = note.title;
  if (editor) {
    const same = seen !== '';
    const { from } = editor.state.selection;
    try {
      editor.commands.setContent(note.doc ?? '', { emitUpdate: false, errorOnInvalidContent: true });
    } catch (error) {
      console.warn('This page has parts the editor does not know', error);
      editor.commands.setContent(note.doc ?? '', { emitUpdate: false });
    }
    if (same && editor.isFocused) putCursor(from);
    seen = textOf(note);
    $('note-full').hidden = true;
  }
}

export function leaveNotes() {
  if (!open) return;
  open = false;
  save();
  asking?.abort();
  editor?.destroy();
  editor = null;
  id = null;
  seen = '';
  dirty = false;
  slash = null;
}

const grow = (area) => {
  area.style.height = 'auto';
  area.style.height = `${area.scrollHeight}px`;
};

function wire(main) {
  $('note-search').addEventListener('input', drawList);
  const title = $('note-title');
  title.addEventListener('input', () => {
    grow(title);
    changed();
  });
  title.addEventListener('keydown', (e) => {
    if (e.key !== 'Enter' || e.isComposing) return;
    e.preventDefault();
    // focus() alone waits a moment, and the next letters would still land in the title.
    editor?.view.focus();
    putCursor(0);
  });
  // A tap on a button must not take the selection out of the text.
  for (const area of [$('note-tools'), $('slash')]) area.addEventListener('pointerdown', (e) => e.preventDefault());
  $('note-tools').addEventListener('click', (e) => useTool(e.target.closest('[data-tool]')?.dataset.tool));
  $('slash').addEventListener('click', (e) => {
    const item = e.target.closest('[data-block]');
    if (item) useBlock(BLOCKS[item.dataset.block]);
  });
  $('note-editor').addEventListener('click', (e) => {
    const link = e.target.closest('a[href]');
    if (link && (e.ctrlKey || e.metaKey || matchMedia('(pointer: coarse)').matches)) window.open(link.href, '_blank', 'noopener');
  });
}

/* ---------- Editor ---------- */

function start({ makeEditor }) {
  editor = makeEditor({
    element: $('note-editor'),
    editorProps: {
      attributes: { 'aria-label': 'Text of the page', role: 'textbox', 'aria-multiline': 'true' },
      handleKeyDown: (_, e) => slashKey(e),
    },
    onUpdate: () => {
      changed();
      findSlash();
    },
    onSelectionUpdate: findSlash,
    onTransaction: placeTools,
    onFocus: placeTools,
    onBlur: () => {
      closeSlash();
      placeTools();
    },
  });
  const note = current();
  if (!note) return;
  // The title may have been typed before the editor was there.
  if (dirty) {
    const typed = $('note-title').value;
    fill(note);
    $('note-title').value = typed;
    changed();
  } else fill(note);
  grow($('note-title'));
}

// The nearest place for text, because the text there may be a different one now.
function putCursor(at) {
  if (!editor) return;
  const { tr, selection } = editor.state;
  const { constructor: Kind } = selection;
  editor.view.dispatch(tr.setSelection(Kind.near(tr.doc.resolve(Math.min(at, tr.doc.content.size)))));
}

const chain = () => editor.chain().focus();
const BLOCKS = [
  ['Text', 'Just write', 'text absatz paragraph', (c) => c.setParagraph()],
  ['Heading 1', 'Big heading', 'h1 überschrift titel', (c) => c.setHeading({ level: 1 })],
  ['Heading 2', 'Medium heading', 'h2 überschrift', (c) => c.setHeading({ level: 2 })],
  ['Heading 3', 'Small heading', 'h3 überschrift', (c) => c.setHeading({ level: 3 })],
  ['To-do list', 'Things to tick off', 'todo aufgabe checkbox task', (c) => c.toggleTaskList()],
  ['Bulleted list', 'Simple list', 'liste punkte bullet', (c) => c.toggleBulletList()],
  ['Numbered list', 'List with numbers', 'liste nummern 1.', (c) => c.toggleOrderedList()],
  ['Toggle', 'Hides text until you open it', 'klappen ausklappen aufklappen details', (c) => c.setDetails().updateAttributes('details', { open: true })],
  ['Quote', 'A quotation', 'zitat', (c) => c.toggleBlockquote()],
  ['Code', 'Program text', 'programm', (c) => c.toggleCodeBlock()],
  ['Divider', 'A line between parts', 'linie trenner strich', (c) => c.setHorizontalRule()],
  ['Page inside', 'A new page in this page', 'seite unterseite subpage', null],
].map(([name, hint, more, run]) => ({ name, hint, find: `${name} ${more}`.toLowerCase(), run }));

function useTool(tool) {
  if (!tool || !editor) return;
  if (tool === 'slash') {
    const { $from } = editor.state.selection;
    chain().insertContent($from.parent.textContent && $from.parentOffset ? ' /' : '/').run();
  } else if (tool === 'task') chain().toggleTaskList().run();
  else if (tool === 'bullet') chain().toggleBulletList().run();
  else if (tool === 'link') linkForm();
  else chain().toggleMark(tool).run();
}

function linkForm() {
  const now = editor.getAttributes('link').href ?? '';
  const { empty } = editor.state.selection;
  openForm({
    title: 'Link',
    fields: [{ name: 'href', label: 'Address', value: now, attrs: 'required maxlength="2000" inputmode="url" placeholder="example.com"' }],
    save: ({ href }) => {
      const url = /^https?:\/\//i.test(href.trim()) ? href.trim() : `https://${href.trim()}`;
      if (!URL.canParse(url)) return 'This is not a web address.';
      if (empty && !now) chain().insertContent({ type: 'text', text: href.trim(), marks: [{ type: 'link', attrs: { href: url } }] }).run();
      else chain().extendMarkRange('link').setLink({ href: url }).run();
    },
    remove: now && (() => chain().extendMarkRange('link').unsetLink().run()),
    removeLabel: 'Remove link',
  });
}

const narrow = matchMedia('(max-width: 900px)');
// On a big screen the buttons appear above selected text, on a phone they stay above the page.
function placeTools() {
  const tools = $('note-tools');
  if (!tools || !editor) return;
  for (const b of tools.children) {
    const name = { task: 'taskList', bullet: 'bulletList' }[b.dataset.tool] ?? b.dataset.tool;
    if (name !== 'slash') b.setAttribute('aria-pressed', editor.isActive(name));
  }
  if (narrow.matches) {
    tools.removeAttribute('style');
    return;
  }
  const { from, to, empty } = editor.state.selection;
  const show = !empty && editor.isFocused && editor.state.doc.textBetween(from, to, ' ').trim();
  tools.classList.toggle('show', !!show);
  if (!show) return;
  const page = $('note-page').getBoundingClientRect();
  const at = editor.view.coordsAtPos(from);
  tools.style.left = `${Math.max(8, Math.min(at.left - page.left, page.width - tools.offsetWidth - 8))}px`;
  tools.style.top = `${at.top - page.top - tools.offsetHeight - 8}px`;
}

function findSlash() {
  const { $from, empty } = editor.state.selection;
  const before = empty && $from.parent.type.name !== 'codeBlock' ? $from.parent.textBetween(0, $from.parentOffset, ' ', ' ') : '';
  const match = before.match(/(?:^|\s)\/([\p{L}\p{N} .]{0,20})$/u);
  const query = match?.[1].toLowerCase() ?? '';
  const items = match ? BLOCKS.filter((b) => b.find.includes(query)) : [];
  if (!items.length || (slash?.shut && slash.shut === $from.start())) {
    if (!match) slash = null;
    $('slash').hidden = true;
    if (slash && !slash.shut) slash = null;
    return;
  }
  slash = { items, at: Math.min(slash?.at ?? 0, items.length - 1), from: $from.pos - match[1].length - 1, to: $from.pos, start: $from.start() };
  drawSlash();
}

function drawSlash() {
  const box = $('slash');
  box.innerHTML = slash.items.map((b, i) => `<button type="button" role="option" tabindex="-1" data-block="${BLOCKS.indexOf(b)}" aria-selected="${i === slash.at}"><b>${b.name}</b><span>${b.hint}</span></button>`).join('');
  box.hidden = false;
  const at = editor.view.coordsAtPos(slash.from);
  const view = visualViewport ?? { width: innerWidth, height: innerHeight, offsetTop: 0 };
  const bottom = view.offsetTop + view.height;
  const below = bottom - at.bottom - 16;
  const above = at.top - view.offsetTop - 16;
  const up = below < 220 && above > below;
  box.style.maxHeight = `${Math.max(120, Math.min(340, up ? above : below))}px`;
  box.style.left = `${Math.max(8, Math.min(at.left, view.width - box.offsetWidth - 8))}px`;
  box.style.top = `${up ? at.top - box.offsetHeight - 6 : at.bottom + 6}px`;
  box.children[slash.at].scrollIntoView({ block: 'nearest' });
}

function closeSlash() {
  slash = null;
  const box = $('slash');
  if (box) box.hidden = true;
}

function slashKey(e) {
  if (!slash || slash.shut) return false;
  if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
    slash.at = (slash.at + (e.key === 'ArrowDown' ? 1 : slash.items.length - 1)) % slash.items.length;
    drawSlash();
  } else if (e.key === 'Enter' || e.key === 'Tab') useBlock(slash.items[slash.at]);
  else if (e.key === 'Escape') {
    slash = { shut: slash.start };
    $('slash').hidden = true;
  } else return false;
  return true;
}

function useBlock(block) {
  const { from, to } = slash;
  closeSlash();
  const c = chain().deleteRange({ from, to });
  if (block.run) block.run(c).run();
  else {
    c.run();
    addNote(id);
  }
}

/* ---------- Clicks ---------- */

function addNote(parent) {
  save();
  const note = newNote({ parent });
  folded.delete(parent);
  focusTitle = true;
  S.update((d) => ({ notes: [...d.notes, note] }));
  location.hash = `notes/${note.id}`;
}

export const noteActions = {
  'new-note': (where) => addNote(where === 'inside' ? id : null),
  'fold-note': (of) => {
    if (!folded.delete(of)) folded.add(of);
    drawList();
  },
  'delete-note': () => {
    save();
    const note = current();
    const gone = withInside(notes(), note.id);
    dirty = false;
    S.update((d) => ({ notes: d.notes.filter((n) => !gone.has(n.id)) }));
    toast(gone.size > 1 ? `Deleted ${noteTitle(note)} and ${gone.size - 1} ${gone.size === 2 ? 'page' : 'pages'} inside` : `Deleted ${noteTitle(note)}`);
    location.hash = note.parent && !gone.has(note.parent) && notes().some((n) => n.id === note.parent) ? `notes/${note.parent}` : 'notes';
  },
  'note-icon': () => {
    const set = (value) => S.update((d) => ({ notes: d.notes.map((n) => (n.id === id ? { ...n, icon: value, at: Date.now() } : n)) }));
    save();
    openForm({
      title: 'Symbol of this page',
      fields: [],
      html: `<div class="chips symbols">${EMOJI.map((e) => `<button type="button" data-symbol="${e}">${e}</button>`).join('')}</div>`,
      submit: 'No symbol',
      ready: (form) => form.querySelector('.symbols').addEventListener('click', (e) => {
        const { symbol } = e.target.dataset;
        if (!symbol) return;
        form.closest('dialog').close();
        set(symbol);
      }),
      save: () => { set(''); },
    });
  },
  'stop-asking': () => asking?.abort(),
  'forget-answer': () => {
    asking?.abort();
    chat = [];
    drawAnswer();
  },
  'keep-answer': () => {
    if (!editor || !current()) return;
    editor.chain().focus('end').insertContent(textDoc(chat.at(-1).content).content).run();
    toast('Added to the end of this page', false);
  },
};

/* ---------- Questions ---------- */

function drawAnswer(state = '') {
  const box = $('note-answer');
  if (!box) return;
  const last = chat.at(-1);
  const question = chat.findLast((t) => t.role === 'user');
  box.className = question ? 'card answer' : '';
  box.innerHTML = question ? `<h2></h2><p></p><div class="chips">${asking ? '<button type="button" data-act="stop-asking">Stop</button>'
    : `${last.role === 'assistant' ? '<button type="button" data-act="keep-answer">Add to this page</button>' : ''}<button type="button" data-act="forget-answer">Close</button>`}</div>` : '';
  if (!question) return;
  box.querySelector('h2').textContent = question.content;
  box.querySelector('p').textContent = state || (last.role === 'assistant' ? last.content : 'Claude is reading your notes');
}

const TROUBLE = {
  rate_limited: 'Your Claude limit is reached. Try again later.', session_expired: 'Sign in to Claude again, then ask once more.',
  not_granted: 'Daygrid is not allowed to ask Claude. Open Daygrid again to allow it.', refused: 'Claude did not want to answer this. Try to ask it differently.',
  cancelled: 'Stopped.',
};

export async function ask(question) {
  if (asking || !question.trim()) return;
  save();
  const mine = new AbortController();
  asking = mine;
  $('ask').value = '';
  // The last answers go along, so that "and shorter" works. An unanswered question does not.
  if (chat.at(-1)?.role === 'user') chat.pop();
  chat = [...chat.slice(-6), { role: 'user', content: question.trim() }];
  drawAnswer();
  $('note-ask').classList.add('busy');
  let trouble = '';
  try {
    const rules = buildQuestion(question, { data: S.getData(), openId: id, now: S.now() });
    const { text, truncated } = await askClaude([{ role: 'user', content: rules }, ...chat], {
      signal: mine.signal,
      onText: ({ text: soFar }) => {
        const p = $('note-answer')?.querySelector('p');
        if (p) p.textContent = soFar;
      },
    });
    chat.push({ role: 'assistant', content: truncated ? `${text}\n\n(The answer was too long and stops here.)` : text });
  } catch (error) {
    console.warn('Claude could not answer', error);
    trouble = [error?.text, TROUBLE[error?.code] ?? 'Claude did not answer. Try again.'].filter(Boolean).join('\n\n');
  }
  asking = null;
  $('note-ask')?.classList.remove('busy');
  drawAnswer(trouble);
}

export const startNotes = (say) => { toast = say; };
