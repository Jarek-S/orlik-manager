import { formatMatchDate, todayInPoland } from './match-date';

describe('match date', () => {
  it('is shown in Polish time whatever the browser zone', () => {
    expect(formatMatchDate('2026-12-06T19:00:00Z', 'pl')).toBe('niedziela, 6 grudnia 2026 20:00');
    expect(formatMatchDate('2026-07-05T18:00:00Z', 'en')).toBe('Sunday, July 5, 2026 at 08:00 PM');
  });

  it('starts the date field at today in Poland', () => {
    expect(todayInPoland(new Date('2026-12-31T23:30:00Z'))).toBe('2027-01-01');
  });
});
