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
