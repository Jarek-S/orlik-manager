import { Component, inject } from '@angular/core';
import { TranslocoDirective } from '@jsverse/transloco';
import { Session } from '../../core/auth/session';
import { MyAccount } from '../account/my-account';

@Component({
  selector: 'app-home-page',
  imports: [TranslocoDirective, MyAccount],
  template: `
    <div *transloco="let t" class="flex flex-col items-center gap-8 px-6 py-16">
      <h1 class="glow-bar text-4xl font-bold tracking-wide uppercase">{{ t('app.name') }}</h1>
      @if (session.signedIn()) {
        <app-my-account />
      }
    </div>
  `,
})
export class HomePage {
  protected readonly session = inject(Session);
}
