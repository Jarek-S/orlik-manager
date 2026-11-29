import { calendarI18n } from './calendar-i18n';

describe('calendar texts', () => {
  const polish = calendarI18n('pl', (key) => `[${key}]`);

  it('name days and months in the language, weeks from Monday', () => {
    expect(polish.formatWeekdayName!(1)).toBe('pon.');
    expect(polish.labelWeekday!(0)).toBe('niedziela');
    expect(polish.formatHeader!(11, 2026)).toBe('grudzień 2026');
    expect(polish.months!()[0]).toBe('styczeń');
    expect(polish.firstDayOfWeek!()).toBe(1);
  });

  it('take the button labels from the translations', () => {
    expect(polish.labelNext!()).toBe('[calendar.nextMonth]');
  });
});
