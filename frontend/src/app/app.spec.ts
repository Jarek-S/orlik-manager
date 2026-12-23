import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import pl from '../../public/i18n/pl.json';
import { App } from './app';
import { Session } from './core/auth/session';

describe('App', () => {
  const signedIn = signal(false);
  const session = {
    signedIn,
    displayName: signal<string | null>('Anna'),
    signIn: vi.fn(),
    signOut: vi.fn(),
  };

  beforeEach(() => {
    signedIn.set(false);
    session.signIn.mockClear();
    session.signOut.mockClear();
    TestBed.configureTestingModule({
      imports: [
        App,
        TranslocoTestingModule.forRoot({
          langs: { pl },
          translocoConfig: { availableLangs: ['pl'], defaultLang: 'pl' },
        }),
      ],
      providers: [provideRouter([]), { provide: Session, useValue: session }],
    });
  });

  async function render(): Promise<HTMLElement> {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  it('shows the platform name', async () => {
    const page = await render();

    expect(page.querySelector('header')?.textContent).toContain('Orlik Manager');
  });

  it('links the privacy policy, the terms and the contact address in the footer', async () => {
    const page = await render();
    const links = [...page.querySelectorAll('footer a')].map((link) => link.getAttribute('href'));

    expect(links).toEqual(['/privacy', '/terms', 'mailto:jarek@orlik.net.pl']);
  });

  it('offers signing in to a visitor', async () => {
    const page = await render();
    const button = page.querySelector('[data-testid="auth"]') as HTMLButtonElement;

    expect(button.textContent).toContain('Zaloguj się');
    expect(page.querySelector('app-side-menu')).toBeNull();
    button.click();
    expect(session.signIn).toHaveBeenCalled();
  });

  it('shows the signed-in user and signing out', async () => {
    signedIn.set(true);
    const page = await render();
    const button = page.querySelector('[data-testid="auth"]') as HTMLButtonElement;

    expect(page.querySelector('header')?.textContent).toContain('Anna');
    expect(page.querySelector('app-side-menu')).not.toBeNull();
    expect(button.textContent).toContain('Wyloguj się');
    button.click();
    expect(session.signOut).toHaveBeenCalled();
  });
});
