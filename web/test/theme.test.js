import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { COLORS, SHADES, shade, toLch } from '../js/theme.js';

const css = readFileSync(new URL('../style.css', import.meta.url), 'utf8');
const hexOf = (rgb) => rgb.map((c) => c.toString(16).padStart(2, '0')).join('');

test('the style sheet and the list of shades belong together', () => {
  const used = [...css.matchAll(/var\(--c-([0-9a-f]{6}), (\d+) (\d+) (\d+)\)/g)];
  for (const [, name, ...rgb] of used) assert.equal(hexOf(rgb.map(Number)), name);
  assert.deepEqual([...new Set(used.map((u) => u[1]))].sort(), [...SHADES].sort());
  assert.equal(css.match(/--c-/g).length, used.length);
});
test('purple stays exactly as it is', () => {
  for (const hex of SHADES) shade(hex, COLORS.purple).forEach((c, i) => assert.ok(Math.abs(c - parseInt(hex.slice(i * 2, i * 2 + 2), 16)) <= 1, hex));
});
test('every color keeps the light and dark steps', () => {
  for (const [name, color] of Object.entries(COLORS)) {
    for (const hex of SHADES) assert.ok(Math.abs(toLch(hexOf(shade(hex, color)))[0] - toLch(hex)[0]) < 0.012, `${name} ${hex}`);
  }
});
