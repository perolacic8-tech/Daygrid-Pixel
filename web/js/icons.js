// Line icons, drawn on a 24 by 24 grid.
const PATHS = {
  today: '<circle cx="12" cy="12" r="4"/><path d="M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6 7 7M17 17l1.4 1.4M18.4 5.6 17 7M7 17l-1.4 1.4"/>',
  food: '<path d="M7 3v7a2 2 0 0 0 4 0V3M9 12v9M17 3c-2 1-3 4-3 7v3h3zm0 10v8"/>',
  grades: '<path d="M3 9.5 12 5l9 4.5-9 4.5zM7 12v4.5c3 2 7 2 10 0V12"/>',
  nba: '<circle cx="12" cy="12" r="8.5"/><path d="M12 3.5v17M3.500 12h17M6 6c3.300 3 3.300 9 0 12M18 6c-3.300 3-3.300 9 0 12"/>',
  me: '<circle cx="12" cy="8.5" r="3.5"/><path d="M5 20c.6-3.8 3.400-6 7-6s6.400 2.200 7 6"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  left: '<path d="m14 6-6 6 6 6"/>',
  right: '<path d="m10 6 6 6-6 6"/>',
  send: '<path d="M12 19V6M6 11l6-6 6 6"/>',
  check: '<path d="m6 12.500 4 4 8-9"/>',
  close: '<path d="m7 7 10 10M17 7 7 17"/>',
};
export const icon = (name) =>
  `<svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">${PATHS[name]}</svg>`;
