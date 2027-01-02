import { Component, inject, input } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideArrowLeft } from '@ng-icons/lucide';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map } from 'rxjs';
import { ApiError } from '../../shared/api-error/api-error';
import { GroupScorersDocument } from './scorers.generated';

/** Goals and assists in all matches of a group (`/groups/<id>/scorers`), for its members. */
@Component({
  selector: 'app-group-scorers',
  imports: [TranslocoDirective, RouterLink, HlmButton, NgIcon, ApiError],
  providers: [provideIcons({ lucideArrowLeft })],
  host: { class: 'flex min-h-0 flex-col' },
  template: `
    <div *transloco="let t; prefix: 'scorers'" class="panel-page items-center">
      @if (page.isLoading()) {
        <p class="text-muted-foreground">{{ t('loading') }}</p>
      } @else if (page.error()) {
        <section class="glass-panel flex w-full max-w-md flex-col gap-4 p-6">
          <p class="font-medium">{{ t('error') }}</p>
          <app-api-error [error]="page.error()" />
          <a hlmBtn routerLink="/" class="self-start">{{ t('home') }}</a>
        </section>
      } @else if (page.value(); as data) {
        <section
          aria-labelledby="scorers-title"
          class="glass-panel flex min-h-0 w-full max-w-xl flex-col gap-4 p-6"
        >
          <header class="flex shrink-0 flex-col gap-1">
            <a
              [routerLink]="['/groups', id()]"
              class="mb-2 flex items-center gap-1.5 self-start text-sm wrap-anywhere text-muted-foreground hover:text-foreground hover:underline"
            >
              <ng-icon name="lucideArrowLeft" aria-hidden="true" class="shrink-0" />
              {{ data.group.name }}
            </a>
            <h1 id="scorers-title" class="text-2xl font-semibold">{{ t('title') }}</h1>
            @if (data.groupScorers.players.length) {
              <p class="text-sm text-muted-foreground">
                {{ t('played', { count: data.groupScorers.matches }) }} {{ t('hint') }}
              </p>
            }
          </header>
          <div class="panel-list">
            @if (data.groupScorers.players.length) {
              <table class="w-full text-left" aria-labelledby="scorers-title">
                <thead class="text-sm text-muted-foreground">
                  <tr>
                    <th scope="col" class="w-8 py-2 pr-2 font-normal">
                      <span aria-hidden="true">#</span>
                      <span class="sr-only">{{ t('place') }}</span>
                    </th>
                    <th scope="col" class="py-2 font-normal">{{ t('player') }}</th>
                    <th scope="col" class="py-2 pl-3 text-right font-normal">{{ t('goals') }}</th>
                    <th scope="col" class="py-2 pl-3 text-right font-normal">{{ t('assists') }}</th>
                    <th scope="col" class="py-2 pl-3 text-right font-normal">{{ t('matches') }}</th>
                  </tr>
                </thead>
                <tbody>
                  @for (player of data.groupScorers.players; track player.playerId) {
                    <tr class="border-t border-white/15 tabular-nums">
                      <td class="py-2 pr-2 text-muted-foreground">{{ player.place }}</td>
                      <th scope="row" class="py-2 font-normal wrap-anywhere">
                        {{ player.name ?? t('formerPlayer') }}
                        @if (player.me) {
                          <span class="text-sm text-primary">{{ t('me') }}</span>
                        }
                      </th>
                      <td class="py-2 pl-3 text-right font-semibold">{{ player.goals }}</td>
                      <td class="py-2 pl-3 text-right">{{ player.assists }}</td>
                      <td class="py-2 pl-3 text-right">{{ player.matches }}</td>
                    </tr>
                  }
                </tbody>
              </table>
            } @else {
              <p class="text-muted-foreground">{{ t('empty') }}</p>
            }
          </div>
        </section>
      }
    </div>
  `,
})
export class GroupScorers {
  private readonly apollo = inject(Apollo);

  /** Route parameter: the group. */
  readonly id = input.required<string>();

  protected readonly page = rxResource({
    params: () => this.id(),
    stream: ({ params: groupId }) =>
      this.apollo
        .query({
          query: GroupScorersDocument,
          variables: { groupId },
          fetchPolicy: 'network-only',
        })
        .pipe(map(({ data }) => data ?? null)),
  });
}
