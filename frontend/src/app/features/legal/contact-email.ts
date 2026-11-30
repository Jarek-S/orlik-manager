import { Component } from '@angular/core';
import { LEGAL } from './legal-details';

/** The contact address as a mailto link, joined in the browser (not as one string in the page). */
@Component({
  selector: 'app-contact-email',
  template: `<a class="underline" [href]="'mailto:' + address">{{ address }}</a>`,
})
export class ContactEmail {
  protected readonly address = LEGAL.email.join('@');
}
