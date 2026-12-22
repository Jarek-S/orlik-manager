import { TestBed } from '@angular/core/testing';
import { TranslocoTestingModule } from '@jsverse/transloco';
import pl from '../../../../public/i18n/pl.json';
import { QrCode, qrPath } from './qr-code';

describe('QrCode', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [
        TranslocoTestingModule.forRoot({
          langs: { pl },
          translocoConfig: { availableLangs: ['pl'], defaultLang: 'pl' },
        }),
      ],
    });
  });

  it('draws a square code with the three finder patterns in its corners', () => {
    const { size, path } = qrPath('https://orlik.net.pl/m/AbCdEfGh1234');

    expect(size).toBeGreaterThanOrEqual(21);
    expect((size - 17) % 4).toBe(0);
    for (const corner of ['M0 0h1', `M${size - 1} 0h1`, `M0 ${size - 1}h1`]) {
      expect(path).toContain(corner);
    }
    expect(path).not.toContain(`M${size - 1} ${size - 1}h1`);
  });

  it('shows the code of the link after a click and hides it again', async () => {
    const fixture = TestBed.createComponent(QrCode);
    fixture.componentRef.setInput('url', 'https://orlik.net.pl/m/AbCdEfGh1234');
    fixture.componentRef.setInput('label', 'Kod QR');
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const button = element.querySelector('button')!;

    expect(element.querySelector('[data-testid="qr-code"]')).toBeNull();
    button.click();
    await fixture.whenStable();

    const svg = element.querySelector('[data-testid="qr-code"]')!;
    expect(svg.getAttribute('aria-label')).toBe(
      'Kod QR z linkiem https://orlik.net.pl/m/AbCdEfGh1234',
    );
    expect(svg.querySelector('path')?.getAttribute('d')).toBe(
      qrPath('https://orlik.net.pl/m/AbCdEfGh1234').path,
    );
    expect(button.textContent).toContain('Ukryj kod');

    button.click();
    await fixture.whenStable();
    expect(element.querySelector('[data-testid="qr-code"]')).toBeNull();
  });
});
