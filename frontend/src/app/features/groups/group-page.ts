import { Component, inject, input } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideArrowLeft } from '@ng-icons/lucide';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map } from 'rxjs';
import { GroupDocument } from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';

/** A group for its members (`/groups/<id>`): its players and their roles. */
@Component({
  selector: 'app-group-page',
  imports: [TranslocoDirective, RouterLink, HlmButton, ApiError, NgIcon],
  providers: [provideIcons({ lucideArrowLeft })],
  host: { class: 'flex min-h-0 flex-col' },
  template: `
    <div *transloco="let t; prefix: 'groups'" class="panel-page items-center">
      @if (group.isLoading()) {
        <p class="text-muted-foreground">{{ t('page.loading') }}</p>
      } @else if (group.error()) {
        <section class="glass-panel flex w-full max-w-md flex-col gap-4 p-6">
          <p class="font-medium">{{ t('page.error') }}</p>
          <app-api-error [error]="group.error()" />
          <a hlmBtn routerLink="/" class="self-start">{{ t('page.back') }}</a>
        </section>
      } @else if (group.value(); as group) {
        <section
          aria-labelledby="group-title"
          class="glass-panel flex min-h-0 w-full max-w-xl flex-col gap-6 p-6"
        >
          <header class="flex shrink-0 flex-col gap-1">
            <a
              routerLink="/"
              class="mb-2 flex items-center gap-1.5 self-start text-sm text-muted-foreground hover:text-foreground hover:underline"
            >
              <ng-icon name="lucideArrowLeft" aria-hidden="true" />
              {{ t('page.back') }}
            </a>
            <h1 id="group-title" class="text-2xl font-semibold wrap-break-word">
              {{ group.name }}
            </h1>
            <p class="text-sm text-muted-foreground" data-testid="my-role">
              {{
                group.myRole
                  ? t('page.myRole', { role: t('role.' + group.myRole) })
                  : t('page.operator')
              }}
            </p>
          </header>
          <div class="flex min-h-0 flex-col gap-2">
            <h2 class="shrink-0 font-semibold">
              {{ t('page.players', { count: group.players.length }) }}
            </h2>
            <ul class="panel-list flex flex-col gap-1" data-testid="players">
              @for (player of group.players; track player.id) {
                <li class="flex items-baseline justify-between gap-4 border-t border-white/15 py-2">
                  <span class="min-w-0 wrap-break-word">
                    {{ player.displayName }}
                    @if (player.me) {
                      <span class="text-sm text-muted-foreground">({{ t('page.me') }})</span>
                    }
                  </span>
                  @if (player.role !== 'PLAYER') {
                    <span class="shrink-0 text-sm text-primary">{{
                      t('role.' + player.role)
                    }}</span>
                  }
                </li>
              }
            </ul>
          </div>
        </section>
      }
    </div>
  `,
})
export class GroupPage {
  private readonly apollo = inject(Apollo);

  /** Route parameter. */
  readonly id = input.required<string>();

  protected readonly group = rxResource({
    params: () => this.id(),
    stream: ({ params: id }) =>
      this.apollo
        .query({ query: GroupDocument, variables: { id }, fetchPolicy: 'network-only' })
        .pipe(map((result) => result.data?.group ?? null)),
  });
}
