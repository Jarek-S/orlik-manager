import {
  afterNextRender,
  Component,
  DestroyRef,
  ElementRef,
  inject,
  input,
  signal,
  viewChild,
} from '@angular/core';
import { TranslocoDirective, TranslocoService } from '@jsverse/transloco';
import { environment } from '../../../environments/environment';
import { TURNSTILE, type Turnstile } from './turnstile';

/**
 * Cloudflare Turnstile's "I am not a robot" check for public forms. Invisible while it passes by itself in the
 * background (most people never see it); the widget, as wide as the form, appears only when Cloudflare needs a
 * click. {@link token} holds the one-time token for the next request (null until the check passes). A token works
 * once: call {@link reset} after sending it. A form sent before the check has passed sets {@link waiting}: the
 * component says what is going on, and the form sends itself once {@link token} is there.
 */
@Component({
  selector: 'app-human-check',
  imports: [TranslocoDirective],
  // Neither the host nor the widget's container is a box of its own: while Cloudflare shows nothing, the form's
  // spacing has no empty slot for it
  host: { class: 'contents' },
  template: `<div #widget class="contents"></div>
    @if (waiting() && !unavailable()) {
      <p *transloco="let t" role="status" class="text-sm text-muted-foreground">
        {{ interactive() ? t('humanCheck.confirm') : t('humanCheck.checking') }}
      </p>
    }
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

  /** The form was sent before the check passed and waits for it. */
  readonly waiting = input(false);

  /** The token for the next request; null while the check has not passed (or after a reset). */
  readonly token = signal<string | null>(null);
  protected readonly unavailable = signal(false);
  /** Cloudflare shows its checkbox: the person has to click it. */
  protected readonly interactive = signal(false);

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
            appearance: 'interaction-only',
            size: 'flexible',
            callback: (token) => this.token.set(token),
            'before-interactive-callback': () => this.interactive.set(true),
            'after-interactive-callback': () => this.interactive.set(false),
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
