import { Component, computed, inject, input, output, signal } from '@angular/core';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import {
  ChooseGroupMatchSelectorDocument,
  type GroupMatchFieldsFragment,
  type GroupMatchListFieldsFragment,
} from './matches.generated';
import { ApiError } from '../../shared/api-error/api-error';

interface GroupMember {
  readonly id: string;
  readonly displayName: string;
  readonly hasAccount: boolean;
}

/** Who picks the teams of a match: everybody sees it, whoever runs the group chooses among players with an account. */
@Component({
  selector: 'app-match-selector',
  imports: [TranslocoDirective, HlmButton, ApiError],
  host: { class: 'block' },
  template: `
    <div *transloco="let t; prefix: 'matches.selector'" class="flex flex-col gap-2">
      @if (choosing()) {
        <div class="flex flex-col gap-1">
          <label class="text-sm" [for]="'selector-' + match().id">{{ t('label') }}</label>
          <select
            #player
            class="form-input"
            [id]="'selector-' + match().id"
            [attr.aria-describedby]="'selector-hint-' + match().id"
          >
            <option class="bg-(--navy-950)" value="">{{ t('nobody') }}</option>
            @for (person of candidates(); track person.id) {
              <option
                class="bg-(--navy-950)"
                [value]="person.id"
                [selected]="person.id === match().selector?.playerId"
              >
                {{ person.displayName }}
              </option>
            }
          </select>
          <p class="text-sm text-muted-foreground" [id]="'selector-hint-' + match().id">
            {{ t('hint') }}
          </p>
        </div>
        @if (error()) {
          <app-api-error [error]="error()" />
        }
        <div class="flex gap-2">
          <button hlmBtn size="sm" type="button" [disabled]="busy()" (click)="choose(player.value)">
            {{ t('save') }}
          </button>
          <button hlmBtn variant="ghost" size="sm" type="button" (click)="close()">
            {{ t('cancel') }}
          </button>
        </div>
      } @else if (match().selector || manages()) {
        <div class="flex flex-wrap items-center gap-x-3 gap-y-1">
          @if (match().selector; as selector) {
            <p
              class="text-sm wrap-anywhere"
              [class.text-primary]="selector.me"
              data-testid="selector"
            >
              {{
                selector.me ? t('you') : t('someone', { name: selector.name ?? t('formerPlayer') })
              }}
            </p>
          }
          @if (manages()) {
            <button hlmBtn variant="outline" size="sm" type="button" (click)="choosing.set(true)">
              {{ t(match().selector ? 'change' : 'choose') }}
            </button>
          }
        </div>
      }
    </div>
  `,
})
export class MatchSelector {
  private readonly apollo = inject(Apollo);

  readonly match = input.required<GroupMatchFieldsFragment>();
  /** Players on the group's list. */
  readonly players = input<readonly GroupMember[]>([]);
  /** The signed-in user runs the group and it is open. */
  readonly manages = input(false);
  readonly changed = output<GroupMatchListFieldsFragment>();

  /** Only somebody who can sign in picks the teams; they need not play in the match. */
  protected readonly candidates = computed(() =>
    this.players().filter((player) => player.hasAccount),
  );
  protected readonly choosing = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);

  protected close(): void {
    this.choosing.set(false);
    this.error.set(null);
  }

  /** @param playerId empty: nobody, the owner and admins pick the teams */
  protected choose(playerId: string): void {
    this.busy.set(true);
    this.error.set(null);
    this.apollo
      .mutate({
        mutation: ChooseGroupMatchSelectorDocument,
        fetchPolicy: 'no-cache',
        variables: { matchId: this.match().id, playerId: playerId || null },
      })
      .subscribe({
        next: ({ data }) => {
          this.busy.set(false);
          this.close();
          if (data) {
            this.changed.emit(data.chooseGroupMatchSelector);
          }
        },
        error: (error: unknown) => {
          this.busy.set(false);
          this.error.set(error);
        },
      });
  }
}
