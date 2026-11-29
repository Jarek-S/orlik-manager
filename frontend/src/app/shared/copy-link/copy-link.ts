import { Component, DestroyRef, inject, input, signal } from '@angular/core';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';

/**
 * A link to pass on: shown in full (selectable, also when the clipboard is unavailable) with a copy button that
 * confirms the copy for a moment.
 */
@Component({
  selector: 'app-copy-link',
  imports: [TranslocoDirective, HlmButton],
  template: `
    <div *transloco="let t" class="flex flex-col gap-2 sm:flex-row">
      <input
        class="form-input min-w-0 flex-1 font-mono text-sm"
        readonly
        [value]="url()"
        [attr.aria-label]="label()"
        (focus)="select($event)"
      />
      <button hlmBtn [variant]="variant()" type="button" (click)="copy()">
        {{ copied() ? t('copyLink.copied') : label() }}
      </button>
    </div>
  `,
})
export class CopyLink {
  private readonly destroyRef = inject(DestroyRef);
  private timer?: ReturnType<typeof setTimeout>;

  readonly url = input.required<string>();
  /** The button's text, e.g. "Copy the link for players". */
  readonly label = input.required<string>();
  readonly variant = input<'default' | 'secondary' | 'outline'>('default');

  protected readonly copied = signal(false);

  constructor() {
    this.destroyRef.onDestroy(() => clearTimeout(this.timer));
  }

  protected async copy(): Promise<void> {
    try {
      await navigator.clipboard.writeText(this.url());
    } catch {
      return;
    }
    this.copied.set(true);
    clearTimeout(this.timer);
    this.timer = setTimeout(() => this.copied.set(false), 2000);
  }

  protected select(event: FocusEvent): void {
    (event.target as HTMLInputElement).select();
  }
}
