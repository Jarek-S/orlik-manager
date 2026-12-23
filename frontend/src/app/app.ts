import { CdkScrollable } from '@angular/cdk/scrolling';
import { Component, ElementRef, inject, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterOutlet } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { Session } from './core/auth/session';
import { environment } from '../environments/environment';
import { LanguageSwitcher } from './core/i18n/language-switcher';
import { SideMenu } from './core/navigation/side-menu';
import { ContactEmail } from './features/legal/contact-email';

@Component({
  imports: [
    CdkScrollable,
    RouterOutlet,
    RouterLink,
    TranslocoDirective,
    HlmButtonImports,
    LanguageSwitcher,
    ContactEmail,
    SideMenu,
  ],
  selector: 'app-root',
  templateUrl: './app.html',
})
export class App {
  protected readonly session = inject(Session);
  protected readonly signInEnabled = environment.signInEnabled;

  private readonly page = viewChild<ElementRef<HTMLElement>>('page');

  constructor() {
    // The page scrolls, not the window, so a new page has to be brought to its top here
    inject(Router)
      .events.pipe(takeUntilDestroyed())
      .subscribe((event) => {
        const page = this.page()?.nativeElement;
        if (event instanceof NavigationEnd && page) {
          page.scrollTop = 0;
        }
      });
  }
}
