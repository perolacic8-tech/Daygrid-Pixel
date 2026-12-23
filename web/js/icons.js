// Line icons, drawn on a 24 by 24 grid.
const PATHS = {
  today: '<circle cx="12" cy="12" r="4"/><path d="M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6 7 7M17 17l1.4 1.4M18.4 5.6 17 7M7 17l-1.4 1.4"/>',
  food: '<path d="M7 3v7a2 2 0 0 0 4 0V3M9 12v9M17 3c-2 1-3 4-3 7v3h3zm0 10v8"/>',
  grades: '<path d="M3 9.5 12 5l9 4.5-9 4.5zM7 12v4.5c3 2 7 2 10 0V12"/>',
  nba: '<circle cx="12" cy="12" r="8.5"/><path d="M12 3.5v17M3.500 12h17M6 6c3.300 3 3.300 9 0 12M18 6c-3.300 3-3.300 9 0 12"/>',
  me: '<circle cx="12" cy="8.5" r="3.5"/><path d="M5 20c.6-3.8 3.400-6 7-6s6.400 2.200 7 6"/>',
  notes: '<path d="M6 3.500h8l4 4v13H6zM14 3.500v4h4M9 12h6M9 16h6"/>',
  down: '<path d="m6 10 6 6 6-6"/>',
  trash: '<path d="M5 7h14M10 7V4.500h4V7M7 7l.8 12.500h8.400L17 7M10.500 11v5M13.500 11v5"/>',
  bold: '<path d="M8 5h5a3.300 3.300 0 0 1 0 6.600H8zM8 11.600h6a3.700 3.700 0 0 1 0 7.400H8z"/>',
  italic: '<path d="M11 5h6M7 19h6M14 5l-4 14"/>',
  underline: '<path d="M7 4v7a5 5 0 0 0 10 0V4M6 20h12"/>',
  strike: '<path d="M4 12h16M16.500 7.500C16 5.700 14.300 5 12 5c-2.600 0-4.500 1.200-4.500 3.300 0 1.500 1 2.400 2.500 3M7.500 16c.5 2 2.300 3 4.700 3 2.600 0 4.600-1.200 4.600-3.500"/>',
  code: '<path d="m8.500 7-5 5 5 5M15.500 7l5 5-5 5"/>',
  link: '<path d="M10 14a4 4 0 0 0 5.700 0l3-3A4 4 0 0 0 13 5.300l-1 1M14 10a4 4 0 0 0-5.700 0l-3 3a4 4 0 0 0 5.700 5.700l1-1"/>',
  list: '<path d="M9.500 7H20M9.500 12H20M9.500 17H20M4.800 7h.1M4.800 12h.1M4.800 17h.1"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  left: '<path d="m14 6-6 6 6 6"/>',
  right: '<path d="m10 6 6 6-6 6"/>',
  send: '<path d="M12 19V6M6 11l6-6 6 6"/>',
  check: '<path d="m6 12.500 4 4 8-9"/>',
  close: '<path d="m7 7 10 10M17 7 7 17"/>',
};
export const icon = (name) =>
  `<svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">${PATHS[name]}</svg>`;
