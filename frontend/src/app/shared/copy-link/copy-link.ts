import { Component, computed, DestroyRef, DOCUMENT, inject, input, signal } from '@angular/core';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';

/**
 * A link to pass on: shown in full (selectable, also when the clipboard is unavailable) with a button. The button
 * copies the link, which confirms the copy for a moment; or, given {@link shareLabel}, on a phone that can share, opens
 * the phone's share sheet instead (WhatsApp, Messenger, …, and "copy" too). A computer copies: its share window offers
 * mail and the like, rarely the messengers, and a post is pasted anyway.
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
      @if (sharing()) {
        <button hlmBtn [variant]="variant()" type="button" (click)="share()">
          {{ shareLabel() }}
        </button>
      } @else {
        <button hlmBtn [variant]="variant()" type="button" (click)="copy()">
          {{ copied() ? t('copyLink.copied') : label() }}
        </button>
      }
    </div>
  `,
})
export class CopyLink {
  private readonly destroyRef = inject(DestroyRef);
  private readonly window = inject(DOCUMENT).defaultView;
  private timer?: ReturnType<typeof setTimeout>;

  readonly url = input.required<string>();
  /** The copy button's text, e.g. "Copy the link for players". */
  readonly label = input.required<string>();
  readonly variant = input<'default' | 'secondary' | 'outline'>('default');
  /** The share button's text on a phone; without it the link is only copied (a private link). */
  readonly shareLabel = input<string>();
  /** The title shared with the link, e.g. the place and the date. */
  readonly shareTitle = input<string>();

  protected readonly copied = signal(false);
  /** A phone (a touch screen) whose browser can share. */
  private readonly phoneCanShare =
    !!this.window &&
    'share' in this.window.navigator &&
    !!this.window.matchMedia?.('(pointer: coarse)').matches;
  protected readonly sharing = computed(() => this.phoneCanShare && !!this.shareLabel());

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

  protected share(): void {
    // Closing the share sheet without choosing rejects: nothing to say
    this.window?.navigator
      .share({ title: this.shareTitle(), url: this.url() })
      .catch(() => undefined);
  }

  protected select(event: FocusEvent): void {
    (event.target as HTMLInputElement).select();
  }
}
