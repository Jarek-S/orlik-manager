import { Component, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map } from 'rxjs';
import { Session } from '../../core/auth/session';
import { MeDocument } from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';
import { DeleteAccount } from './delete-account';

/** The signed-in user's platform account (GraphQL `me`), the page `/account`. */
@Component({
  selector: 'app-my-account',
  imports: [TranslocoDirective, HlmButton, RouterLink, ApiError, DeleteAccount],
  templateUrl: './my-account.html',
  host: { class: 'block px-4 py-10' },
})
export class MyAccount {
  private readonly apollo = inject(Apollo);
  private readonly session = inject(Session);

  /** Just deleted: the page says so, already signed out. */
  protected readonly deleted = signal(false);

  protected readonly account = rxResource({
    stream: () =>
      this.apollo.query({ query: MeDocument }).pipe(map((result) => result.data?.me ?? null)),
  });

  protected forget(): void {
    this.deleted.set(true);
    this.session.forget();
    void this.apollo.client.clearStore();
  }
}
