import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Session } from '../../core/auth/session';
import { MyAccount } from '../account/my-account';
import { MyGroups } from '../groups/my-groups';

@Component({
  selector: 'app-home-page',
  imports: [TranslocoDirective, RouterLink, HlmButton, MyAccount, MyGroups],
  template: `
    <div *transloco="let t" class="flex flex-col items-center gap-8 px-6 py-16">
      <h1 class="glow-bar text-4xl font-bold tracking-wide uppercase">{{ t('app.name') }}</h1>
      <section class="glass-panel flex w-full max-w-md flex-col items-center gap-4 p-6 text-center">
        <p class="text-lg">{{ t('home.quickListIntro') }}</p>
        <a hlmBtn size="lg" routerLink="/new">{{ t('home.createQuickList') }}</a>
      </section>
      @if (session.signedIn()) {
        <app-my-groups />
        <app-my-account />
      }
    </div>
  `,
})
export class HomePage {
  protected readonly session = inject(Session);
}
