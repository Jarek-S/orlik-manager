import { Component, inject, input, OnInit, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { ClaimQuickListDocument } from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';

/**
 * The organizer link (`/o/<token>`): makes this browser an organizer of the list and goes on to the list's public
 * page, replacing the address — the secret token does not stay in the history or the address bar.
 */
@Component({
  selector: 'app-claim-quick-list',
  imports: [TranslocoDirective, RouterLink, HlmButton, ApiError],
  template: `
    <div *transloco="let t; prefix: 'quickList'" class="flex justify-center px-4 py-10">
      @if (error()) {
        <section class="glass-panel flex w-full max-w-xl flex-col gap-4 p-6">
          <p class="font-medium">{{ t('claim.error') }}</p>
          <app-api-error [error]="error()" />
          <a hlmBtn routerLink="/new" class="self-start">{{ t('page.newList') }}</a>
        </section>
      } @else {
        <p class="text-muted-foreground">{{ t('claim.loading') }}</p>
      }
    </div>
  `,
})
export class ClaimQuickList implements OnInit {
  private readonly apollo = inject(Apollo);
  private readonly router = inject(Router);

  /** From the route `/o/:token`. */
  readonly token = input.required<string>();

  protected readonly error = signal<unknown>(null);

  ngOnInit(): void {
    this.apollo
      .mutate({
        mutation: ClaimQuickListDocument,
        fetchPolicy: 'no-cache',
        variables: { organizerToken: this.token() },
      })
      .subscribe({
        next: (result) => {
          const list = result.data?.claimQuickList;
          if (list) {
            void this.router.navigate(['/m', list.token], { replaceUrl: true });
          }
        },
        error: (error: unknown) => this.error.set(error),
      });
  }
}
