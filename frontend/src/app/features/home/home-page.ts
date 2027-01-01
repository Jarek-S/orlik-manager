import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Session } from '../../core/auth/session';
import { MyGroups } from '../groups/my-groups';
import { NearestMatch } from '../matches/nearest-match';

/** A visitor is offered a quick list; a signed-in user their nearest match and groups (a quick list is in the menu). */
@Component({
  selector: 'app-home-page',
  imports: [TranslocoDirective, RouterLink, HlmButton, MyGroups, NearestMatch],
  // With a match above the groups the whole page scrolls, without one only the list of groups
  host: { class: 'flex min-h-0 flex-col has-[app-nearest-match>section]:shrink-0' },
  template: `
    <ng-container *transloco="let t">
      @if (session.signedIn()) {
        <div class="panel-page mx-auto w-full max-w-152">
          <!-- Apart from the start page's code: most of what it needs is about matches -->
          @defer (on immediate) {
            <app-nearest-match />
          }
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
