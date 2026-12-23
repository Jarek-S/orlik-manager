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
  template: `
    <section
      *transloco="let t; prefix: 'groups'"
      aria-labelledby="my-groups-title"
      class="glass-panel flex w-full max-w-md flex-col gap-4 p-6"
    >
      <h2 id="my-groups-title" class="text-xl font-semibold">{{ t('mine.title') }}</h2>
      @if (groups.isLoading()) {
        <p class="text-muted-foreground">{{ t('mine.loading') }}</p>
      } @else if (groups.error()) {
        <p class="font-medium">{{ t('mine.error') }}</p>
        <app-api-error [error]="groups.error()" />
      } @else {
        <ul class="flex flex-col gap-2">
          @for (group of groups.value(); track group.id) {
            <li>
              <a
                [routerLink]="['/groups', group.id]"
                class="flex items-baseline justify-between gap-4 rounded-md border border-white/15 px-3 py-2 hover:bg-white/10"
              >
                <span class="min-w-0 font-medium wrap-break-word">{{ group.name }}</span>
                @if (group.myRole; as role) {
                  <span class="shrink-0 text-sm text-muted-foreground">{{
                    t('role.' + role)
                  }}</span>
                }
              </a>
            </li>
          } @empty {
            <li class="text-muted-foreground">{{ t('mine.empty') }}</li>
          }
        </ul>
        <a hlmBtn routerLink="/groups/new" class="self-start">{{ t('mine.create') }}</a>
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
