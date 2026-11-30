import { Component, inject, ViewEncapsulation } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { TranslocoService } from '@jsverse/transloco';
import { ContactEmail } from './contact-email';
import { LEGAL } from './legal-details';

/*
 * The privacy policy and the terms in Polish (binding), English and German. Legal texts are whole documents, not
 * short interface texts, so each language has its own template instead of Transloco keys; the provider's details
 * come from legal-details.ts. Changing a document: change all three languages and the date.
 */

abstract class LegalText {
  protected readonly legal = LEGAL;

  /** "Name, address" and, when set, the tax number with the language's label. */
  protected provider(taxIdLabel: string): string {
    const parts = [LEGAL.provider, LEGAL.address];
    return LEGAL.taxId ? `${parts.join(', ')}, ${taxIdLabel} ${LEGAL.taxId}` : parts.join(', ');
  }
}

@Component({
  selector: 'app-privacy-pl',
  imports: [ContactEmail],
  templateUrl: './privacy-pl.html',
})
class PrivacyPl extends LegalText {}

@Component({
  selector: 'app-privacy-en',
  imports: [ContactEmail],
  templateUrl: './privacy-en.html',
})
class PrivacyEn extends LegalText {}

@Component({
  selector: 'app-privacy-de',
  imports: [ContactEmail],
  templateUrl: './privacy-de.html',
})
class PrivacyDe extends LegalText {}

@Component({
  selector: 'app-terms-pl',
  imports: [ContactEmail, RouterLink],
  templateUrl: './terms-pl.html',
})
class TermsPl extends LegalText {}

@Component({
  selector: 'app-terms-en',
  imports: [ContactEmail, RouterLink],
  templateUrl: './terms-en.html',
})
class TermsEn extends LegalText {}

@Component({
  selector: 'app-terms-de',
  imports: [ContactEmail, RouterLink],
  templateUrl: './terms-de.html',
})
class TermsDe extends LegalText {}

abstract class LegalPage {
  protected readonly lang = toSignal(inject(TranslocoService).langChanges$, {
    initialValue: 'pl',
  });
}

/** `/privacy` in the language of the app. */
@Component({
  selector: 'app-privacy-policy',
  styleUrl: './legal-pages.css',
  encapsulation: ViewEncapsulation.None,
  imports: [PrivacyPl, PrivacyEn, PrivacyDe],
  template: `
    <div class="flex justify-center px-4 py-10">
      <article class="glass-panel legal-text w-full max-w-3xl p-6 sm:p-10">
        @switch (lang()) {
          @case ('en') {
            <app-privacy-en />
          }
          @case ('de') {
            <app-privacy-de />
          }
          @default {
            <app-privacy-pl />
          }
        }
      </article>
    </div>
  `,
})
export class PrivacyPolicy extends LegalPage {}

/** `/terms` in the language of the app. */
@Component({
  selector: 'app-terms',
  styleUrl: './legal-pages.css',
  encapsulation: ViewEncapsulation.None,
  imports: [TermsPl, TermsEn, TermsDe],
  template: `
    <div class="flex justify-center px-4 py-10">
      <article class="glass-panel legal-text w-full max-w-3xl p-6 sm:p-10">
        @switch (lang()) {
          @case ('en') {
            <app-terms-en />
          }
          @case ('de') {
            <app-terms-de />
          }
          @default {
            <app-terms-pl />
          }
        }
      </article>
    </div>
  `,
})
export class Terms extends LegalPage {}
