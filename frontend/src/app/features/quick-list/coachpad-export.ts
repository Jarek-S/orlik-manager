import { Component, computed, DOCUMENT, inject, input } from '@angular/core';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { android, touchScreen } from '../../shared/device';
import { QrCode } from '../../shared/qr-code/qr-code';
import { coachPadLink, playerLink } from './links';

/**
 * Published teams into the CoachPad match notebook (an Android app), which fetches them itself by the list's token
 * (contract: szybka-lista.md, "Składy w notatniku CoachPad"). An Android phone opens the app straight away (or its
 * Google Play page); a computer shows a QR code of the players' link for the notebook's scanner. Nothing elsewhere.
 */
@Component({
  selector: 'app-coachpad-export',
  imports: [TranslocoDirective, HlmButton, QrCode],
  template: `
    @if (!hidden) {
      <div
        *transloco="let t; prefix: 'quickList.coachPad'"
        class="flex flex-col gap-2 border-t border-white/15 pt-4"
        data-testid="coachpad-export"
      >
        @if (android) {
          <a hlmBtn variant="secondary" class="self-start" [href]="appLink()">{{ t('open') }}</a>
          <p class="text-sm text-muted-foreground">{{ t('openHint') }}</p>
        } @else {
          <app-qr-code [url]="link()" [label]="t('qr')">
            <p class="text-sm text-muted-foreground">{{ t('qrHint') }}</p>
          </app-qr-code>
        }
      </div>
    }
  `,
})
export class CoachPadExport {
  private readonly document = inject(DOCUMENT);
  private readonly window = this.document.defaultView;

  /** Public link token of the list. */
  readonly token = input.required<string>();

  protected readonly android = android(this.window);
  /** An iPhone or another touch screen without Android: no CoachPad there. */
  protected readonly hidden = !this.android && touchScreen(this.window);
  protected readonly appLink = computed(() => coachPadLink(this.token()));
  protected readonly link = computed(() => playerLink(this.document.location.origin, this.token()));
}
