import { Component, inject, input, output, signal } from '@angular/core';
import { TranslocoDirective, TranslocoService } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideTrash2 } from '@ng-icons/lucide';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map, type Observable } from 'rxjs';
import {
  DeleteFormerPlayerDocument,
  type GroupFieldsFragment,
  RestorePlayerDocument,
} from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';

type FormerPlayer = NonNullable<GroupFieldsFragment['formerPlayers']>[number];

/**
 * For whoever runs the group: folded away, those who left it or were removed. One of them can be put back on the list
 * (then invited like anybody else) or deleted for good. Every change gives the whole group back.
 */
@Component({
  selector: 'app-former-players',
  imports: [TranslocoDirective, HlmButton, NgIcon, ApiError],
  providers: [provideIcons({ lucideTrash2 })],
  host: { class: 'block' },
  template: `
    <details
      #details
      *transloco="let t; prefix: 'groups.former'"
      class="border-t border-white/15 py-2"
      data-testid="former-players"
      (toggle)="details.scrollIntoView?.({ block: 'nearest' })"
    >
      <summary class="min-h-8 cursor-pointer content-center text-sm text-muted-foreground">
        {{ t('title', { count: players().length }) }}
      </summary>
      @if (!readOnly()) {
        <p class="py-1 text-sm text-muted-foreground">{{ t('hint') }}</p>
      }
      @if (error()) {
        <app-api-error [error]="error()" />
      }
      <ul class="flex flex-col">
        @for (player of players(); track player.id) {
          <li class="border-t border-white/15 py-2">
            @if (!readOnly() && confirming() === player.id) {
              <div class="flex flex-wrap items-center gap-2">
                <p class="w-full text-sm wrap-break-word">
                  {{ t('deleteQuestion', { name: player.displayName }) }}
                </p>
                <button
                  hlmBtn
                  variant="destructive"
                  size="sm"
                  type="button"
                  [disabled]="busy()"
                  (click)="delete(player)"
                >
                  {{ t('deleteConfirm') }}
                </button>
                <button hlmBtn variant="ghost" size="sm" type="button" (click)="confirming.set('')">
                  {{ t('deleteCancel') }}
                </button>
              </div>
            } @else {
              <div class="flex min-h-8 items-center gap-3">
                <div class="min-w-0 flex-1 sm:flex sm:items-center sm:gap-3">
                  <p class="wrap-break-word sm:flex-1">{{ player.displayName }}</p>
                  <p class="text-sm text-muted-foreground sm:shrink-0">
                    {{ t('left', { date: day(player) }) }}
                  </p>
                </div>
                @if (!readOnly()) {
                  <button
                    hlmBtn
                    variant="outline"
                    size="sm"
                    type="button"
                    class="shrink-0"
                    [disabled]="busy()"
                    [attr.aria-label]="t('restoreName', { name: player.displayName })"
                    (click)="restore(player)"
                  >
                    {{ t('restore') }}
                  </button>
                  <button
                    hlmBtn
                    variant="ghost"
                    size="icon-sm"
                    type="button"
                    class="shrink-0 text-destructive"
                    [disabled]="busy()"
                    [attr.aria-label]="t('delete', { name: player.displayName })"
                    (click)="confirming.set(player.id)"
                  >
                    <ng-icon name="lucideTrash2" aria-hidden="true" />
                  </button>
                }
              </div>
            }
          </li>
        }
      </ul>
    </details>
  `,
})
export class FormerPlayers {
  private readonly apollo = inject(Apollo);
  private readonly transloco = inject(TranslocoService);

  readonly players = input.required<readonly FormerPlayer[]>();
  /** In a closed group: only the list. */
  readonly readOnly = input(false);
  readonly changed = output<GroupFieldsFragment>();

  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);
  /** Id of the player asked about before deleting. */
  protected readonly confirming = signal('');

  protected restore(player: FormerPlayer): void {
    this.run(
      this.apollo
        .mutate({
          mutation: RestorePlayerDocument,
          fetchPolicy: 'no-cache',
          variables: { playerId: player.id },
        })
        .pipe(map((result) => result.data?.restorePlayer)),
    );
  }

  protected delete(player: FormerPlayer): void {
    this.run(
      this.apollo
        .mutate({
          mutation: DeleteFormerPlayerDocument,
          fetchPolicy: 'no-cache',
          variables: { playerId: player.id },
        })
        .pipe(map((result) => result.data?.deleteFormerPlayer)),
    );
  }

  private run(change: Observable<GroupFieldsFragment | undefined>): void {
    this.busy.set(true);
    this.error.set(null);
    change.subscribe({
      next: (group) => {
        this.busy.set(false);
        this.confirming.set('');
        if (group) {
          this.changed.emit(group);
        }
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.error.set(error);
      },
    });
  }

  protected day(player: FormerPlayer): string {
    return new Intl.DateTimeFormat(this.transloco.getActiveLang(), { dateStyle: 'short' }).format(
      new Date(player.leftAt),
    );
  }
}
