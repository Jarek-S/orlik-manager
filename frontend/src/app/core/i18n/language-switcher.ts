import { Component, inject } from '@angular/core';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { LANGS } from './i18n.providers';
import { Language } from './language';

/** PL / EN / DE buttons; each language's name is written in that language (`lang.<code>`). */
@Component({
  selector: 'app-language-switcher',
  imports: [TranslocoDirective, HlmButtonImports],
  template: `
    <div *transloco="let t" role="group" class="flex gap-1" [attr.aria-label]="t('lang.label')">
      @for (lang of langs; track lang) {
        <button
          hlmBtn
          type="button"
          size="sm"
          [variant]="language.active() === lang ? 'secondary' : 'ghost'"
          [attr.aria-pressed]="language.active() === lang"
          [attr.lang]="lang"
          [title]="t('lang.' + lang)"
          (click)="language.use(lang)"
        >
          {{ lang.toUpperCase() }}
        </button>
      }
    </div>
  `,
})
export class LanguageSwitcher {
  protected readonly language = inject(Language);
  protected readonly langs = LANGS;
}
