import { detectLang } from './i18n.providers';

describe('detectLang', () => {
  it('keeps the language the user picked', () => {
    expect(detectLang('en', 'de')).toBe('en');
  });

  it('follows the browser when the platform speaks its language', () => {
    expect(detectLang(null, 'de')).toBe('de');
    expect(detectLang('fr', 'en')).toBe('en');
  });

  it('falls back to Polish', () => {
    expect(detectLang(null, 'fr')).toBe('pl');
    expect(detectLang(null, undefined)).toBe('pl');
  });
});
