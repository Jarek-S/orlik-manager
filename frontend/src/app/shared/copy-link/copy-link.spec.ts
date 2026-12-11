import { Component, input } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslocoTestingModule } from '@jsverse/transloco';
import pl from '../../../../public/i18n/pl.json';
import { CopyLink } from './copy-link';

@Component({
  imports: [CopyLink],
  template: `<app-copy-link
    url="https://orlik.net.pl/m/abc"
    label="Kopiuj link"
    [shareLabel]="shareLabel()"
    shareTitle="Orlik — sobota"
  />`,
})
class Host {
  readonly shareLabel = input<string>();
}

describe('CopyLink', () => {
  const share = vi.fn(() => Promise.resolve());
  const writeText = vi.fn(() => Promise.resolve());

  /** A touch screen or a mouse, and a browser that can share or not. */
  function device(touch: boolean, canShare: boolean): void {
    vi.stubGlobal(
      'matchMedia',
      vi.fn((query: string) => ({ matches: touch && query === '(pointer: coarse)' })),
    );
    if (canShare) {
      Object.defineProperty(navigator, 'share', { value: share, configurable: true });
    }
  }

  beforeEach(() => {
    share.mockClear();
    writeText.mockClear();
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    TestBed.configureTestingModule({
      imports: [
        TranslocoTestingModule.forRoot({
          langs: { pl },
          translocoConfig: { availableLangs: ['pl'], defaultLang: 'pl' },
        }),
      ],
    });
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    Reflect.deleteProperty(navigator, 'share');
    Reflect.deleteProperty(navigator, 'clipboard');
  });

  async function render(shareLabel?: string): Promise<HTMLButtonElement> {
    const fixture = TestBed.createComponent(Host);
    fixture.componentRef.setInput('shareLabel', shareLabel);
    await fixture.whenStable();
    return (fixture.nativeElement as HTMLElement).querySelector('button')!;
  }

  it('shares the link on a phone that can share', async () => {
    device(true, true);
    const button = await render('Udostępnij link');

    button.click();

    expect(button.textContent).toContain('Udostępnij link');
    expect(share).toHaveBeenCalledWith({
      title: 'Orlik — sobota',
      url: 'https://orlik.net.pl/m/abc',
    });
    expect(writeText).not.toHaveBeenCalled();
  });

  it('copies the link on a computer, also one that can share', async () => {
    device(false, true);
    const button = await render('Udostępnij link');

    button.click();

    expect(button.textContent).toContain('Kopiuj link');
    expect(writeText).toHaveBeenCalledWith('https://orlik.net.pl/m/abc');
    expect(share).not.toHaveBeenCalled();
  });

  it('only copies a link not meant to be shared, also on a phone', async () => {
    device(true, true);
    const button = await render();

    button.click();

    expect(button.textContent).toContain('Kopiuj link');
    expect(writeText).toHaveBeenCalled();
    expect(share).not.toHaveBeenCalled();
  });
});
