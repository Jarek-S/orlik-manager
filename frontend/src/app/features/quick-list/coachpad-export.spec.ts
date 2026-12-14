import { TestBed } from '@angular/core/testing';
import { TranslocoTestingModule } from '@jsverse/transloco';
import pl from '../../../../public/i18n/pl.json';
import { CoachPadExport } from './coachpad-export';

describe('CoachPadExport', () => {
  const userAgent = navigator.userAgent;

  /** A browser on a touch screen or with a mouse, on Android or not. */
  function device(touch: boolean, agent: string): void {
    vi.stubGlobal(
      'matchMedia',
      vi.fn((query: string) => ({ matches: touch && query === '(pointer: coarse)' })),
    );
    Object.defineProperty(navigator, 'userAgent', { value: agent, configurable: true });
  }

  async function render(): Promise<HTMLElement> {
    TestBed.configureTestingModule({
      imports: [
        TranslocoTestingModule.forRoot({
          langs: { pl },
          translocoConfig: { availableLangs: ['pl'], defaultLang: 'pl' },
        }),
      ],
    });
    const fixture = TestBed.createComponent(CoachPadExport);
    fixture.componentRef.setInput('token', 'AbCdEfGh1234');
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  afterEach(() => {
    vi.unstubAllGlobals();
    Object.defineProperty(navigator, 'userAgent', { value: userAgent, configurable: true });
  });

  it('opens CoachPad on an Android phone, or its Google Play page without it', async () => {
    device(true, 'Mozilla/5.0 (Linux; Android 15; Pixel 9) Chrome/140.0 Mobile Safari/537.36');
    const element = await render();

    const link = element.querySelector('a')!;
    expect(link.textContent).toContain('Otwórz w CoachPadzie');
    expect(link.getAttribute('href')).toBe(
      'intent://import?list=AbCdEfGh1234#Intent;scheme=coachpad;package=eu.coachpad;' +
        'S.browser_fallback_url=https%3A%2F%2Fplay.google.com%2Fstore%2Fapps%2Fdetails%3Fid%3Deu.coachpad;end',
    );
    expect(element.querySelector('button')).toBeNull();
  });

  it('shows a computer the QR code of the players’ link for the notebook to scan', async () => {
    device(false, 'Mozilla/5.0 (X11; Linux x86_64) Chrome/140.0 Safari/537.36');
    const element = await render();

    expect(element.querySelector('a')).toBeNull();
    const button = element.querySelector('button')!;
    expect(button.textContent).toContain('Kod QR dla CoachPada');
    button.click();
    await new Promise((resolve) => setTimeout(resolve));

    expect(element.querySelector('[data-testid="qr-code"]')?.getAttribute('aria-label')).toContain(
      `${location.origin}/m/AbCdEfGh1234`,
    );
    expect(element.textContent).toContain('Skanuj kod listy');
  });

  it('shows nothing on an iPhone, where there is no CoachPad', async () => {
    device(
      true,
      'Mozilla/5.0 (iPhone; CPU iPhone OS 26_0 like Mac OS X) Mobile/15E148 Safari/604.1',
    );
    const element = await render();

    expect(element.querySelector('[data-testid="coachpad-export"]')).toBeNull();
  });
});
