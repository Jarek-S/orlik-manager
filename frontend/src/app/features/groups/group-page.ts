import { Component, computed, inject, input, linkedSignal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideArrowLeft, lucidePencil } from '@ng-icons/lucide';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map } from 'rxjs';
import { GroupDocument } from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';
import { PlayerForm } from './player-form';

/** A group for its members (`/groups/<id>`): its players and their roles. The owner and admins manage the players. */
@Component({
  selector: 'app-group-page',
  imports: [TranslocoDirective, RouterLink, HlmButton, ApiError, NgIcon, PlayerForm],
  providers: [provideIcons({ lucideArrowLeft, lucidePencil })],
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
            <div class="flex min-h-8 shrink-0 items-center justify-between gap-3">
              <h2 class="font-semibold">
                {{ t('page.players', { count: group.players.length }) }}
              </h2>
              @if (manages() && open() !== 'new') {
                <button hlmBtn size="sm" type="button" (click)="open.set('new')">
                  {{ t('player.add') }}
                </button>
              }
            </div>
            @if (manages() && open() === 'new') {
              <app-player-form
                class="shrink-0"
                [group]="group"
                (changed)="this.group.set($event)"
                (closed)="open.set(null)"
              />
            }
            <ul class="panel-list flex flex-col gap-1" data-testid="players">
              @for (player of group.players; track player.id) {
                <li class="border-t border-white/15 py-2">
                  @if (manages() && open() === player.id) {
                    <app-player-form
                      [group]="group"
                      [player]="player"
                      (changed)="this.group.set($event)"
                      (closed)="open.set(null)"
                    />
                  } @else {
                    <div class="flex min-h-8 items-center gap-3">
                      @if (numbered()) {
                        <span class="w-6 shrink-0 text-right text-muted-foreground tabular-nums">{{
                          player.shirtNumber
                        }}</span>
                      }
                      <span class="min-w-0 flex-1 wrap-break-word">
                        {{ player.displayName }}
                        @if (player.me) {
                          <span class="text-sm text-muted-foreground">({{ t('page.me') }})</span>
                        }
                      </span>
                      @if (player.role !== 'PLAYER') {
                        <span class="shrink-0 text-sm text-primary">{{
                          t('role.' + player.role)
                        }}</span>
                      } @else if (manages() && !player.hasAccount) {
                        <span class="shrink-0 text-sm text-muted-foreground">{{
                          t('player.noAccount')
                        }}</span>
                      }
                      @if (manages()) {
                        <button
                          hlmBtn
                          variant="ghost"
                          size="icon-sm"
                          type="button"
                          class="shrink-0"
                          [attr.aria-label]="t('player.edit', { name: player.displayName })"
                          (click)="open.set(player.id)"
                        >
                          <ng-icon name="lucidePencil" aria-hidden="true" />
                        </button>
                      }
                    </div>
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

  /** The signed-in user runs the group; the backend (`GroupAccess`) decides, this only hides what would fail. */
  protected readonly manages = computed(() => {
    const role = this.group.hasValue() ? this.group.value()?.myRole : null;
    return role === 'OWNER' || role === 'ADMIN';
  });
  /** Room for shirt numbers only when somebody has one. */
  protected readonly numbered = computed(
    () =>
      this.group.hasValue() && !!this.group.value()?.players.some((player) => player.shirtNumber),
  );
  /** The one open form: a new player's, or of the player with this id. */
  protected readonly open = linkedSignal<string, string | null>({
    source: this.id,
    computation: () => null,
  });
}
