import { Component, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { TranslocoDirective } from '@jsverse/transloco';
import { Apollo } from 'apollo-angular';
import { map } from 'rxjs';
import { MeDocument } from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';

/** The signed-in user's platform account (GraphQL `me`). */
@Component({
  selector: 'app-my-account',
  imports: [TranslocoDirective, ApiError],
  templateUrl: './my-account.html',
})
export class MyAccount {
  private readonly apollo = inject(Apollo);

  protected readonly account = rxResource({
    stream: () =>
      this.apollo.query({ query: MeDocument }).pipe(map((result) => result.data?.me ?? null)),
  });
}
