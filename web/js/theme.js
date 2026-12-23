// The color of the app. The style sheet is written in purple, with the purple value of every shade as its default,
// as in var(--c-170c2b, 23 12 43). Another color sets these shades again: just as light and as strong, only turned to
// another place on the color wheel. Colors with a meaning, such as those of the teams, stay.
export const SHADES = `
  0e051e 14082a 150a28 170c2b 1b0e33 1e0f36 25123f 261246 2a0f45 2b1650 2b1749 2c1440 2e1856 3a1032 3a1c5e 3a2068
  3b2466 402c68 482e7c 4a2f7d 54348a 55447d 5637a8 6042a8 6846e2 6d5a96 6e49dd 7a58f2 7c5cf0 8a69ea 8c6cf0 8c6cf2
  8d7bb0 8e70f6 a58af3 a9ecf2 aa92f6 b98cf6 b9a5ff bda6ff c793f5 c8a0f0 cfc3e6 d6beff d9cdf0 e2d0ff e6d9ff ee70be
  eee4ff f0e6ff f7f0ff f7f3ff fbf5ff fbf7ff ff9b6b ffa6d0 ffaadc ffb3d6 ffbee6 ffc4e0 ffc4e2 ffc68f ffd3ea ffd6f0
  ffe6ff fff3f9
`.trim().split(/\s+/);

// Places on the color wheel in degrees: base for the rooms and cards, glow for the light and the accents.
// cool and warm are two more accents, moved only where they would look like the others. soft and softGlow make them weaker.
// strong gives the bright parts, such as the chosen page and the bars, another hue than the rooms.
export const COLORS = {
  purple: { name: 'Purple', base: 295, glow: 347 },
  blue: { name: 'Blue', base: 262, glow: 312 },
  ocean: { name: 'Ocean', base: 222, glow: 178, cool: 300 },
  green: { name: 'Green', base: 160, glow: 128 },
  gold: { name: 'Gold', base: 75, glow: 45, warm: 100 },
  red: { name: 'Red', base: 18, glow: 45, warm: 88 },
  redgrey: { name: 'Red and grey', base: 20, glow: 22, warm: 60, soft: 0.1, strong: 20 },
  redbeige: { name: 'Red and beige', base: 20, glow: 78, warm: 88, softGlow: 0.45 },
  redblue: { name: 'Red and blue', base: 262, glow: 18, strong: 18 },
  pink: { name: 'Pink', base: 345, glow: 300 },
  grey: { name: 'Grey', base: 280, glow: 347, soft: 0.1, softGlow: 0.4 },
};

const toLinear = (c) => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4);
const fromLinear = (c) => (c <= 0.0031308 ? c * 12.92 : 1.055 * c ** (1 / 2.4) - 0.055);

// Oklch: lightness, strength and hue the way the eye sees them.
export function toLch(hex) {
  const [r, g, b] = [0, 2, 4].map((i) => toLinear(parseInt(hex.slice(i, i + 2), 16) / 255));
  const l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
  const m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
  const s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
  const x = 1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s;
  const y = 0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s;
  return [0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s, Math.hypot(x, y), ((Math.atan2(y, x) * 180) / Math.PI + 360) % 360];
}
function toRgb([light, strength, hue]) {
  const x = strength * Math.cos((hue * Math.PI) / 180);
  const y = strength * Math.sin((hue * Math.PI) / 180);
  const l = (light + 0.3963377774 * x + 0.2158037573 * y) ** 3;
  const m = (light - 0.1055613458 * x - 0.0638541728 * y) ** 3;
  const s = (light - 0.0894841775 * x - 1.291485548 * y) ** 3;
  return [4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s, -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s, -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s];
}

export function shade(hex, { base, glow, cool = 203, warm = 65, soft = 1, softGlow = 1, strong }) {
  const [light, strength, hue] = toLch(hex);
  let turned = [light, strength, hue - 65 + warm];
  if (hue > 312) turned = [light, strength * softGlow, hue - 347 + glow];
  else if (hue > 250 && strong != null && strength > 0.12 && light > 0.42 && light < 0.76) turned = [light, strength, hue - 295 + strong];
  else if (hue > 250) turned = [light, strength * soft, hue - 295 + base];
  else if (hue > 150) turned = [light, strength, hue - 203 + cool];
  // A screen cannot show every hue this strong. Then it gets weaker, but never lighter or darker.
  const fits = (rgb) => rgb.every((c) => c > -0.0005 && c < 1.0005);
  let [low, high] = [0, turned[1]];
  if (!fits(toRgb(turned))) {
    for (let i = 0; i < 14; i += 1) {
      const middle = (low + high) / 2;
      if (fits(toRgb([light, middle, turned[2]]))) low = middle;
      else high = middle;
    }
    turned[1] = low;
  }
  return toRgb(turned).map((c) => Math.round(fromLinear(Math.min(Math.max(c, 0), 1)) * 255));
}

export const sampleOf = (key) => (COLORS[key].strong == null ? ['6e49dd', 'ffa6d0'] : ['55447d', '6e49dd']).map((hex) => `rgb(${shade(hex, COLORS[key]).join(' ')})`);

let shown = 'purple';
export function showColor(wanted) {
  const key = Object.hasOwn(COLORS, wanted) ? wanted : 'purple';
  if (key === shown) return;
  shown = key;
  const { style } = document.documentElement;
  for (const hex of SHADES) {
    if (key === 'purple') style.removeProperty(`--c-${hex}`);
    else style.setProperty(`--c-${hex}`, shade(hex, COLORS[key]).join(' '));
  }
  // The logo is a picture, so it is turned as a whole.
  const { base, soft = 1, strong } = COLORS[key];
  style.setProperty('--logo', key === 'purple' ? 'none' : `hue-rotate(${(strong ?? base) - 295}deg) saturate(${strong == null ? soft : 1})`);
  document.querySelector('meta[name=theme-color]').content = `rgb(${shade('170c2b', COLORS[key]).join(', ')})`;
}
