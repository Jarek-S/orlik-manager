import { DOCUMENT } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslocoService, TranslocoTestingModule } from '@jsverse/transloco';
import de from '../../../../public/i18n/de.json';
import en from '../../../../public/i18n/en.json';
import pl from '../../../../public/i18n/pl.json';
import { LANG_STORAGE_KEY } from './i18n.providers';
import { LanguageSwitcher } from './language-switcher';

describe('LanguageSwitcher', () => {
  beforeEach(() => {
    localStorage.removeItem(LANG_STORAGE_KEY);
    TestBed.configureTestingModule({
      imports: [
        LanguageSwitcher,
        TranslocoTestingModule.forRoot({
          langs: { pl, en, de },
          translocoConfig: { availableLangs: ['pl', 'en', 'de'], defaultLang: 'pl' },
          preloadLangs: true,
        }),
      ],
    });
  });

  afterEach(() => localStorage.removeItem(LANG_STORAGE_KEY));

  async function render() {
    const fixture = TestBed.createComponent(LanguageSwitcher);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const button = (lang: string) =>
      element.querySelector(`button[lang="${lang}"]`) as HTMLButtonElement;
    return { fixture, element, button };
  }

  it('offers the three languages, each named in its own language', async () => {
    const { element, button } = await render();

    expect([...element.querySelectorAll('button')].map((b) => b.textContent?.trim())).toEqual([
      'PL',
      'EN',
      'DE',
    ]);
    expect(button('de').title).toBe('Deutsch');
    expect(button('pl').getAttribute('aria-pressed')).toBe('true');
  });

  it('switches the language, marks it and remembers it', async () => {
    const { fixture, button } = await render();

    button('en').click();
    await fixture.whenStable();

    expect(TestBed.inject(TranslocoService).getActiveLang()).toBe('en');
    expect(button('en').getAttribute('aria-pressed')).toBe('true');
    expect(button('pl').getAttribute('aria-pressed')).toBe('false');
    expect(TestBed.inject(DOCUMENT).documentElement.lang).toBe('en');
    expect(localStorage.getItem(LANG_STORAGE_KEY)).toBe('en');
  });
});
