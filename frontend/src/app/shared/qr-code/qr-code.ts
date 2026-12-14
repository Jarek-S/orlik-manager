import { Component, computed, input, signal } from '@angular/core';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import qrcode from 'qrcode-generator';

/** The dark modules of a QR code for the text as one SVG path, one 1×1 square each, and the code's size. */
export function qrPath(text: string): { size: number; path: string } {
  const code = qrcode(0, 'M');
  code.addData(text, 'Byte');
  code.make();
  const size = code.getModuleCount();
  let path = '';
  for (let row = 0; row < size; row++) {
    for (let col = 0; col < size; col++) {
      if (code.isDark(row, col)) {
        path += `M${col} ${row}h1v1h-1z`;
      }
    }
  }
  return { size, path };
}

/**
 * A button that shows a QR code of a link — for a computer: a phone scans it from the screen. Drawn in the browser
 * (no server, no image), black on white with the quiet zone scanners need, also on the dark page.
 */
@Component({
  selector: 'app-qr-code',
  imports: [TranslocoDirective, HlmButton],
  template: `
    <div *transloco="let t" class="flex flex-col items-start gap-3">
      <button
        hlmBtn
        variant="secondary"
        type="button"
        [attr.aria-expanded]="shown()"
        (click)="shown.set(!shown())"
      >
        {{ shown() ? t('qrCode.hide') : label() }}
      </button>
      @if (shown()) {
        <svg
          role="img"
          class="size-56 rounded-md"
          [attr.viewBox]="viewBox()"
          [attr.aria-label]="t('qrCode.alt', { url: url() })"
          data-testid="qr-code"
          shape-rendering="crispEdges"
        >
          <rect [attr.x]="-quiet" [attr.y]="-quiet" width="100%" height="100%" fill="#fff" />
          <path [attr.d]="code().path" fill="#000" />
        </svg>
        <ng-content />
      }
    </div>
  `,
})
export class QrCode {
  protected readonly quiet = 4;

  readonly url = input.required<string>();
  /** The button's text, e.g. "QR code". */
  readonly label = input.required<string>();

  protected readonly shown = signal(false);
  protected readonly code = computed(() => qrPath(this.url()));
  protected readonly viewBox = computed(() => {
    const side = this.code().size + 2 * this.quiet;
    return `${-this.quiet} ${-this.quiet} ${side} ${side}`;
  });
}
