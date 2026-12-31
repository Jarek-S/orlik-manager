import {
  dayOf,
  formatDay,
  formatMatchDate,
  isoDate,
  KICK_OFF_TIMES,
  todayInPoland,
} from './match-date';

describe('match date', () => {
  it('is shown in Polish time whatever the browser zone', () => {
    expect(formatMatchDate('2026-12-06T19:00:00Z', 'pl')).toBe('niedziela, 6 grudnia 2026 20:00');
    expect(formatMatchDate('2026-07-05T18:00:00Z', 'en')).toBe('Sunday, July 5, 2026 at 08:00 PM');
  });

  it('starts the date field at today in Poland', () => {
    expect(todayInPoland(new Date('2026-12-31T23:30:00Z'))).toBe('2027-01-01');
  });
});

describe('picked day', () => {
  it('goes to the API as yyyy-mm-dd and back', () => {
    expect(isoDate(new Date(2026, 0, 5))).toBe('2026-01-05');
    expect(dayOf('2026-12-06')).toEqual(new Date(2026, 11, 6));
  });

  it('is shown with the day of the week in the app language', () => {
    expect(formatDay(new Date(2026, 11, 5), 'pl')).toBe('sob., 5 grudnia 2026');
    expect(formatDay(new Date(2026, 11, 5), 'de')).toBe('Sa., 5. Dezember 2026');
  });
});

describe('kick-off times', () => {
  it('are every quarter of an hour through the day', () => {
    expect(KICK_OFF_TIMES).toHaveLength(96);
    expect(KICK_OFF_TIMES.slice(0, 2)).toEqual(['00:00', '00:15']);
    expect(KICK_OFF_TIMES).toContain('20:30');
    expect(KICK_OFF_TIMES.at(-1)).toBe('23:45');
  });
});
