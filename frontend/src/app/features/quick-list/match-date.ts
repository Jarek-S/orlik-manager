/** The platform's local time zone: match times are Polish times for everyone. */
export const PLATFORM_TIME_ZONE = 'Europe/Warsaw';

/** "sobota, 6 grudnia 2026, 20:00" in the given language, in Polish time. */
export function formatMatchDate(startsAt: string, lang: string): string {
  return new Intl.DateTimeFormat(lang, {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    timeZone: PLATFORM_TIME_ZONE,
  }).format(new Date(startsAt));
}

/** Today in Polish time as yyyy-mm-dd — the earliest day the date field offers. */
export function todayInPoland(now = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: PLATFORM_TIME_ZONE }).format(now);
}

/** A calendar day (local midnight, as the date picker gives it) as yyyy-mm-dd for the API. */
export function isoDate(day: Date): string {
  const pad = (value: number) => String(value).padStart(2, '0');
  return `${day.getFullYear()}-${pad(day.getMonth() + 1)}-${pad(day.getDate())}`;
}

/** A yyyy-mm-dd day as a local-midnight Date for the date picker. */
export function dayOf(isoDay: string): Date {
  const [year, month, day] = isoDay.split('-').map(Number);
  return new Date(year, month - 1, day);
}

/** "sob., 5 grudnia 2026": the picked day in the given language, short enough for the field. */
export function formatDay(day: Date, lang: string): string {
  return new Intl.DateTimeFormat(lang, {
    weekday: 'short',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  }).format(day);
}

/** Kick-off times to pick from: every quarter of an hour, 00:00–23:45. */
export const KICK_OFF_TIMES: readonly string[] = Array.from({ length: 96 }, (_, index) => {
  const pad = (value: number) => String(value).padStart(2, '0');
  return `${pad(Math.floor(index / 4))}:${pad((index % 4) * 15)}`;
});
