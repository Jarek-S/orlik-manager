import { Component, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map } from 'rxjs';
import { MyGroupsDocument } from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';

/** The signed-in user's groups, and the way to a new one. */
@Component({
  selector: 'app-my-groups',
  imports: [TranslocoDirective, RouterLink, HlmButton, ApiError],
  host: { class: 'flex min-h-0 flex-col' },
  template: `
    <section
      *transloco="let t; prefix: 'groups'"
      aria-labelledby="my-groups-title"
      class="glass-panel flex min-h-0 w-full flex-col gap-5 p-6"
    >
      <header class="flex shrink-0 flex-wrap items-center justify-between gap-3">
        <h1 id="my-groups-title" class="text-2xl font-semibold">{{ t('mine.title') }}</h1>
        <a hlmBtn routerLink="/groups/new">{{ t('mine.create') }}</a>
      </header>
      @if (groups.isLoading()) {
        <p class="text-muted-foreground">{{ t('mine.loading') }}</p>
      } @else if (groups.error()) {
        <p class="font-medium">{{ t('mine.error') }}</p>
        <app-api-error [error]="groups.error()" />
      } @else {
        <ul class="panel-list flex flex-col gap-2" data-testid="groups">
          @for (group of groups.value(); track group.id) {
            <li>
              <a
                [routerLink]="['/groups', group.id]"
                class="flex items-baseline justify-between gap-4 rounded-md border border-white/15 px-4 py-3 hover:bg-white/10"
              >
                <span class="min-w-0 font-medium wrap-break-word">
                  {{ group.name }}
                  @if (group.closedAt) {
                    <span class="text-sm font-normal text-muted-foreground"
                      >({{ t('mine.closed') }})</span
                    >
                  }
                </span>
                @if (group.myRole; as role) {
                  <span class="shrink-0 text-sm text-muted-foreground">{{
                    t('role.' + role)
                  }}</span>
                }
              </a>
            </li>
          } @empty {
            <li class="text-muted-foreground">{{ t('mine.empty') }} {{ t('mine.emptyHint') }}</li>
          }
        </ul>
      }
    </section>
  `,
})
export class MyGroups {
  private readonly apollo = inject(Apollo);

  protected readonly groups = rxResource({
    // Always from the API: a group just created must be there
    stream: () =>
      this.apollo
        .query({ query: MyGroupsDocument, fetchPolicy: 'network-only' })
        .pipe(map((result) => result.data?.myGroups ?? [])),
  });
}
