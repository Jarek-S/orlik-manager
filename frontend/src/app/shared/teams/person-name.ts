import { Component, type ElementRef, input, signal, viewChild } from '@angular/core';

/**
 * A name on one line: a long one ends with an ellipsis and shows whole over the row on pointing at it (a mouse) or
 * tapping it (a finger), only when it is actually cut. Screen readers get the whole name anyway.
 */
@Component({
  selector: 'app-person-name',
  host: {
    class: 'relative block min-w-0',
    '(pointerenter)': 'pointed($event)',
    '(pointerleave)': 'left($event)',
    '(pointerup)': 'tapped($event)',
  },
  template: `
    <span #text class="block truncate">{{ name() }}</span>
    @if (open()) {
      <span
        aria-hidden="true"
        class="pointer-events-none absolute top-1/2 -left-1.5 z-10 -translate-y-1/2 rounded-md border border-white/15 bg-popover px-1.5 py-0.5 whitespace-nowrap text-popover-foreground shadow-lg"
        data-testid="full-name"
        >{{ name() }}</span
      >
    }
  `,
})
export class PersonName {
  readonly name = input.required<string>();

  protected readonly open = signal(false);
  private readonly text = viewChild.required<ElementRef<HTMLElement>>('text');

  protected pointed(event: PointerEvent): void {
    if (event.pointerType === 'mouse') {
      this.open.set(this.cut());
    }
  }

  protected left(event: PointerEvent): void {
    if (event.pointerType === 'mouse') {
      this.open.set(false);
    }
  }

  /** A finger has no hover: a tap shows the whole name, the next one hides it. */
  protected tapped(event: PointerEvent): void {
    if (event.pointerType !== 'mouse') {
      this.open.set(!this.open() && this.cut());
    }
  }

  private cut(): boolean {
    const text = this.text().nativeElement;
    return text.scrollWidth > text.clientWidth;
  }
}
