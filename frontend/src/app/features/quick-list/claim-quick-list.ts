import { Component, computed, inject, input, OnInit, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map, type Observable } from 'rxjs';
import {
  ClaimQuickListDocument,
  ClaimQuickListSelectorDocument,
} from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';

/**
 * A secret link to a list: the organizer link (`/o/<token>`) makes this browser an organizer of the list, the selector
 * link (`/s/<token>`, route data `link: 'selector'`) lets it pick the teams of the current date. Then it goes on to
 * the list's public page, replacing the address — the secret token does not stay in the history or the address bar.
 */
@Component({
  selector: 'app-claim-quick-list',
  imports: [TranslocoDirective, RouterLink, HlmButton, ApiError],
  template: `
    <div *transloco="let t; prefix: 'quickList'" class="flex justify-center px-4 py-10">
      @if (error()) {
        <section class="glass-panel flex w-full max-w-xl flex-col gap-4 p-6">
          <p class="font-medium">{{ t(texts() + '.error') }}</p>
          <app-api-error [error]="error()" />
          <a hlmBtn routerLink="/new" class="self-start">{{ t('page.newList') }}</a>
        </section>
      } @else {
        <p class="text-muted-foreground">{{ t(texts() + '.loading') }}</p>
      }
    </div>
  `,
})
export class ClaimQuickList implements OnInit {
  private readonly apollo = inject(Apollo);
  private readonly router = inject(Router);

  /** From the route `/o/:token` or `/s/:token`. */
  readonly token = input.required<string>();
  /** From the route's data: which link this is. */
  readonly link = input<'organizer' | 'selector'>('organizer');

  protected readonly texts = computed(() =>
    this.link() === 'selector' ? 'claimSelector' : 'claim',
  );
  protected readonly error = signal<unknown>(null);

  ngOnInit(): void {
    this.claim().subscribe({
      next: (token) => {
        if (token) {
          void this.router.navigate(['/m', token], { replaceUrl: true });
        }
      },
      error: (error: unknown) => this.error.set(error),
    });
  }

  /** @returns the list's public token */
  private claim(): Observable<string | undefined> {
    if (this.link() === 'selector') {
      return this.apollo
        .mutate({
          mutation: ClaimQuickListSelectorDocument,
          fetchPolicy: 'no-cache',
          variables: { selectorToken: this.token() },
        })
        .pipe(map((result) => result.data?.claimQuickListSelector.token));
    }
    return this.apollo
      .mutate({
        mutation: ClaimQuickListDocument,
        fetchPolicy: 'no-cache',
        variables: { organizerToken: this.token() },
      })
      .pipe(map((result) => result.data?.claimQuickList.token));
  }
}
