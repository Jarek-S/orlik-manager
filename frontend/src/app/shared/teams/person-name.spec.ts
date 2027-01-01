import { TestBed } from '@angular/core/testing';
import { PersonName } from './person-name';

describe('PersonName', () => {
  /** jsdom lays nothing out: the widths say whether the name is cut. */
  async function render(cut: boolean) {
    const fixture = TestBed.createComponent(PersonName);
    fixture.componentRef.setInput('name', 'Bartłomiej Wiśniewski-Grabowski');
    await fixture.whenStable();
    const host = fixture.nativeElement as HTMLElement;
    const text = host.querySelector('span')!;
    Object.defineProperty(text, 'scrollWidth', { value: cut ? 300 : 100 });
    Object.defineProperty(text, 'clientWidth', { value: 100 });
    return { fixture, host };
  }

  function pointer(host: HTMLElement, type: string, pointerType: string): void {
    const event = new Event(type);
    Object.defineProperty(event, 'pointerType', { value: pointerType });
    host.dispatchEvent(event);
  }

  it('shows the whole name over the row while the mouse is on a cut one', async () => {
    const { fixture, host } = await render(true);

    pointer(host, 'pointerenter', 'mouse');
    await fixture.whenStable();
    expect(host.querySelector('[data-testid="full-name"]')?.textContent).toBe(
      'Bartłomiej Wiśniewski-Grabowski',
    );

    pointer(host, 'pointerleave', 'mouse');
    await fixture.whenStable();
    expect(host.querySelector('[data-testid="full-name"]')).toBeNull();
  });

  it('shows nothing more for a name that fits', async () => {
    const { fixture, host } = await render(false);

    pointer(host, 'pointerenter', 'mouse');
    pointer(host, 'pointerup', 'touch');
    await fixture.whenStable();
    expect(host.querySelector('[data-testid="full-name"]')).toBeNull();
  });

  it('shows and hides a cut name on taps', async () => {
    const { fixture, host } = await render(true);

    pointer(host, 'pointerup', 'touch');
    await fixture.whenStable();
    expect(host.querySelector('[data-testid="full-name"]')).not.toBeNull();

    pointer(host, 'pointerup', 'touch');
    await fixture.whenStable();
    expect(host.querySelector('[data-testid="full-name"]')).toBeNull();
  });
});
