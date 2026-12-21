// Dialogs. Each one calls back with the values the person entered.
import { esc } from './views.js';

const dialog = document.getElementById('dialog');
dialog.addEventListener('click', (e) => {
  if (e.target === dialog || e.target.closest('[data-close]')) dialog.close();
});

const input = (f) => {
  const attrs = `id="f-${f.name}" name="${f.name}" ${f.attrs ?? ''}`;
  if (f.type === 'checkbox') return `<label class="tick"><input type="checkbox" ${attrs} ${f.value ? 'checked' : ''}>${f.label}</label>`;
  if (f.type === 'select') {
    return `<label>${f.label}<select ${attrs}>${f.options.map(([v, l]) => `<option value="${esc(v)}" ${String(v) === String(f.value) ? 'selected' : ''}>${esc(l)}</option>`).join('')}</select></label>`;
  }
  return `<label>${f.label}<input type="${f.type ?? 'text'}" ${attrs} value="${esc(f.value)}" autocomplete="off"></label>`;
};

// save gets the values and may return a message when something is wrong.
export function openForm({ title, fields, html = '', submit = 'Save', save, remove, removeLabel = 'Delete', ready }) {
  dialog.innerHTML = `<form method="dialog" class="form"><h2 id="dialog-title">${esc(title)}</h2>
    ${fields.map((f) => (Array.isArray(f) ? `<div class="pair">${f.map(input).join('')}</div>` : input(f))).join('')}${html}
    <p class="problem" role="alert"></p>
    <div class="bar">${remove ? `<button type="button" class="small danger" data-remove>${removeLabel}</button>` : '<span></span>'}
      <span><button type="button" class="small" data-close>Cancel</button><button class="btn pink">${esc(submit)}</button></span></div></form>`;
  const form = dialog.querySelector('form');
  form.addEventListener('submit', (e) => {
    e.preventDefault();
    const problem = save(Object.fromEntries(new FormData(form)), form);
    if (problem) form.querySelector('.problem').textContent = problem;
    else dialog.close();
  });
  form.querySelector('[data-remove]')?.addEventListener('click', () => {
    dialog.close();
    remove();
  });
  ready?.(form);
  dialog.showModal();
}

export function ask({ title, text, yes, onYes }) {
  openForm({ title, fields: [], html: `<p>${esc(text)}</p>`, submit: yes, save: () => { onYes(); } });
}
