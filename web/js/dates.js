// Days are whole numbers (days since 1970), times are minutes after midnight.

const DAY_MS = 86400000;
export const toDay = (d) => Math.floor(Date.UTC(d.getFullYear(), d.getMonth(), d.getDate()) / DAY_MS);
export const fromDay = (day) => new Date(day * DAY_MS);
export const isoWeekday = (day) => fromDay(day).getUTCDay() || 7;
export const mondayOf = (day) => day - isoWeekday(day) + 1;
export const dayToInput = (day) => fromDay(day).toISOString().slice(0, 10);
export const inputToDay = (s) => Math.floor(Date.parse(`${s}T00:00:00Z`) / DAY_MS);
export const formatDay = (day, options) =>
  new Intl.DateTimeFormat('en-GB', { ...options, timeZone: 'UTC' }).format(fromDay(day));
export const formatTime = (min) =>
  `${String(Math.floor(min / 60)).padStart(2, '0')}:${String(min % 60).padStart(2, '0')}`;
export const parseTime = (s) => {
  const [h, m] = s.split(':').map(Number);
  return h * 60 + m;
};
export const formatDuration = (min) =>
  [min >= 60 && `${Math.floor(min / 60)} h`, (min % 60 || min < 60) && `${min % 60} min`].filter(Boolean).join(' ');

export function relativeDay(day, today) {
  const diff = day - today;
  if (diff === 0) return 'today';
  if (diff === 1) return 'tomorrow';
  if (diff === -1) return 'yesterday';
  if (diff > 1 && diff < 7) return formatDay(day, { weekday: 'long' });
  return formatDay(day, { day: 'numeric', month: 'short' });
}
