import { DestroyRef, inject } from '@angular/core';
import { TranslocoService } from '@jsverse/transloco';
import { type BrnCalendarI18n, injectBrnCalendarI18n } from '@spartan-ng/brain/calendar';

type Months = ReturnType<BrnCalendarI18n['months']>;

/** The calendar's texts in `lang`: names of days and months from the browser (Intl), labels from Transloco. */
export function calendarI18n(
  lang: string,
  label: (key: string) => string,
): Partial<BrnCalendarI18n> {
  // 2024-01-07 is a Sunday: index 0 = Sunday, as the calendar counts
  const weekday = (index: number, width: 'short' | 'long') =>
    new Intl.DateTimeFormat(lang, { weekday: width }).format(new Date(2024, 0, 7 + index));
  const month = (index: number, width: 'short' | 'long') =>
    new Intl.DateTimeFormat(lang, { month: width }).format(new Date(2024, index, 1));
  return {
    formatWeekdayName: (index) => weekday(index, 'short'),
    labelWeekday: (index) => weekday(index, 'long'),
    formatHeader: (monthIndex, year) =>
      new Intl.DateTimeFormat(lang, { month: 'long', year: 'numeric' }).format(
        new Date(year, monthIndex, 1),
      ),
    formatMonth: (monthIndex) => month(monthIndex, 'short'),
    months: () => Array.from({ length: 12 }, (_, index) => month(index, 'long')) as Months,
    labelPrevious: () => label('calendar.previousMonth'),
    labelNext: () => label('calendar.nextMonth'),
    labelPreviousYear: () => label('calendar.previousYear'),
    labelNextYear: () => label('calendar.nextYear'),
    labelPreviousYears: () => label('calendar.previousYears'),
    labelNextYears: () => label('calendar.nextYears'),
    // Weeks start on Monday in Poland and Germany (and in most of Europe)
    firstDayOfWeek: () => 1,
  };
}

/**
 * Makes Spartan's calendar follow the app's language (names of days and months, button labels) while the calling
 * component lives. Call it in the constructor of a component with a calendar — the calendar's code then loads only
 * with that (lazy) page, not with the whole app.
 */
export function useCalendarLanguage(): void {
  const transloco = inject(TranslocoService);
  const calendar = injectBrnCalendarI18n();
  const subscription = transloco
    .selectTranslateObject('calendar')
    .subscribe(() =>
      calendar.use(calendarI18n(transloco.getActiveLang(), (key) => transloco.translate(key))),
    );
  inject(DestroyRef).onDestroy(() => subscription.unsubscribe());
}
