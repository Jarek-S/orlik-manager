import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Session } from '../../core/auth/session';
import { MyGroups } from '../groups/my-groups';

/** A visitor is offered a quick list; a signed-in user their groups (a quick list is in the menu). */
@Component({
  selector: 'app-home-page',
  imports: [TranslocoDirective, RouterLink, HlmButton, MyGroups],
  host: { class: 'flex min-h-0 flex-col' },
  template: `
    <ng-container *transloco="let t">
      @if (session.signedIn()) {
        <div class="panel-page mx-auto w-full max-w-152">
          <app-my-groups />
        </div>
      } @else {
        <div class="flex flex-col items-center gap-8 px-6 py-16">
          <h1 class="glow-bar text-4xl font-bold tracking-wide uppercase">{{ t('app.name') }}</h1>
          <section
            class="glass-panel flex w-full max-w-md flex-col items-center gap-4 p-6 text-center"
          >
            <p class="text-lg">{{ t('home.quickListIntro') }}</p>
            <a hlmBtn size="lg" routerLink="/new">{{ t('home.createQuickList') }}</a>
          </section>
        </div>
      }
    </ng-container>
  `,
})
export class HomePage {
  protected readonly session = inject(Session);
}
