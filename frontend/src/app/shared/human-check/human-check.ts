import {
  afterNextRender,
  Component,
  DestroyRef,
  ElementRef,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { TranslocoDirective, TranslocoService } from '@jsverse/transloco';
import { environment } from '../../../environments/environment';
import { TURNSTILE, type Turnstile } from './turnstile';

/**
 * Cloudflare Turnstile's "I am not a robot" check for public forms. Usually it passes by itself; {@link token}
 * holds the one-time token for the next request (null until the check passes). A token works once: call
 * {@link reset} after sending it.
 */
@Component({
  selector: 'app-human-check',
  imports: [TranslocoDirective],
  template: `<div #widget class="min-h-[65px]"></div>
    @if (unavailable()) {
      <p *transloco="let t" role="alert" class="text-sm text-destructive">
        {{ t('humanCheck.unavailable') }}
      </p>
    }`,
})
export class HumanCheck {
  private readonly load = inject(TURNSTILE);
  private readonly transloco = inject(TranslocoService);
  private readonly widget = viewChild.required<ElementRef<HTMLElement>>('widget');
  private turnstile?: Turnstile;
  private widgetId?: string;

  /** The token for the next request; null while the check has not passed (or after a reset). */
  readonly token = signal<string | null>(null);
  protected readonly unavailable = signal(false);

  constructor() {
    const destroyRef = inject(DestroyRef);
    afterNextRender(() => {
      this.load()
        .then((turnstile) => {
          if (this.widgetId !== undefined) {
            return;
          }
          this.turnstile = turnstile;
          this.widgetId = turnstile.render(this.widget().nativeElement, {
            sitekey: environment.turnstileSiteKey,
            language: this.transloco.getActiveLang(),
            theme: 'dark',
            callback: (token) => this.token.set(token),
            'expired-callback': () => this.token.set(null),
            'error-callback': () => this.token.set(null),
          });
        })
        .catch(() => this.unavailable.set(true));
    });
    destroyRef.onDestroy(() => {
      if (this.widgetId !== undefined) {
        this.turnstile?.remove(this.widgetId);
      }
    });
  }

  /** A new check for the next request (the last token was used). */
  reset(): void {
    this.token.set(null);
    if (this.widgetId !== undefined) {
      this.turnstile?.reset(this.widgetId);
    }
  }
}
