import { detectLang } from './i18n.providers';

describe('detectLang', () => {
  it('follows the browser when the platform speaks its language', () => {
    expect(detectLang('de')).toBe('de');
    expect(detectLang('en')).toBe('en');
  });

  it('falls back to Polish', () => {
    expect(detectLang('fr')).toBe('pl');
    expect(detectLang(undefined)).toBe('pl');
  });
});
