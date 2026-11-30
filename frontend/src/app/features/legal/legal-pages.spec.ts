import type { Type } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslocoService, TranslocoTestingModule } from '@jsverse/transloco';
import de from '../../../../public/i18n/de.json';
import en from '../../../../public/i18n/en.json';
import pl from '../../../../public/i18n/pl.json';
import { PrivacyPolicy, Terms } from './legal-pages';

describe('legal pages', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [
        TranslocoTestingModule.forRoot({
          langs: { pl, en, de },
          translocoConfig: { availableLangs: ['pl', 'en', 'de'], defaultLang: 'pl' },
        }),
      ],
      providers: [provideRouter([])],
    });
  });

  async function render(page: Type<unknown>): Promise<HTMLElement> {
    const fixture = TestBed.createComponent(page);
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('shows the privacy policy in the language of the app', async () => {
    const transloco = TestBed.inject(TranslocoService);
    const page = await render(PrivacyPolicy);
    expect(page.querySelector('h1')?.textContent).toBe('Polityka prywatności');
    expect(page.textContent).toContain('orlik_browser');

    transloco.setActiveLang('de');
    await new Promise((resolve) => setTimeout(resolve));
    const german = await render(PrivacyPolicy);
    expect(german.querySelector('h1')?.textContent).toBe('Datenschutzerklärung');
  });

  it('gives the contact address as a link joined in the browser', async () => {
    const page = await render(Terms);
    const link = page.querySelector<HTMLAnchorElement>('a[href^="mailto:"]');

    expect(page.querySelector('h1')?.textContent).toBe('Regulamin serwisu Orlik Manager');
    expect(link?.href).toBe('mailto:jarek@orlik.net.pl');
    expect(page.textContent).toContain(
      'Jarosław Spirydowicz, ul. Brzoskwiniowa 7, 72-010 Police, NIP 9551425987 („Usługodawca”)',
    );
  });
});
