import { Component, inject } from '@angular/core';
import { RouterLink, RouterOutlet } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { Session } from './core/auth/session';
import { environment } from '../environments/environment';
import { LanguageSwitcher } from './core/i18n/language-switcher';
import { ContactEmail } from './features/legal/contact-email';

@Component({
  imports: [
    RouterOutlet,
    RouterLink,
    TranslocoDirective,
    HlmButtonImports,
    LanguageSwitcher,
    ContactEmail,
  ],
  selector: 'app-root',
  templateUrl: './app.html',
})
export class App {
  protected readonly session = inject(Session);
  protected readonly signInEnabled = environment.signInEnabled;
}
