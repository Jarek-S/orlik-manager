import { Component, computed, inject, input, output, signal } from '@angular/core';
import { TranslocoDirective } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideArrowDown, lucideArrowUp, lucideX } from '@ng-icons/lucide';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map, type Observable } from 'rxjs';
import {
  AddToGroupMatchDocument,
  type GroupMatchFieldsFragment,
  type GroupMatchListFieldsFragment,
  MoveInGroupMatchDocument,
  RemoveFromGroupMatchDocument,
  SignUpForGroupMatchDocument,
  WithdrawFromGroupMatchDocument,
} from './matches.generated';
import { ApiError } from '../../shared/api-error/api-error';

type Signup = GroupMatchFieldsFragment['signups'][number];

interface GroupMember {
  readonly id: string;
  readonly displayName: string;
}

/**
 * Who plays in a match and who waits. Members sign up and withdraw; whoever runs the group also signs up others, takes
 * people out and moves them between the list and the waiting list, and after the kick-off corrects who played. Every
 * change gives the group's matches back through {@link changed}.
 */
@Component({
  selector: 'app-match-signups',
  imports: [TranslocoDirective, HlmButton, NgIcon, ApiError],
  providers: [provideIcons({ lucideArrowDown, lucideArrowUp, lucideX })],
  host: { class: 'block' },
  template: `
    <div *transloco="let t; prefix: 'matches.signups'" class="flex flex-col gap-2">
      @if (member()) {
        <div class="flex flex-wrap items-center gap-x-3 gap-y-2">
          @if (mine(); as mine) {
            <p class="text-primary" data-testid="my-signup">
              {{
                mine.waitlistPosition
                  ? t('youWait', { position: mine.waitlistPosition })
                  : t('youPlay')
              }}
            </p>
            @if (!started()) {
              @if (confirming() === mine.playerId) {
                <p class="w-full text-sm">
                  {{ t(deadlinePassed() ? 'withdrawLateQuestion' : 'withdrawQuestion') }}
                </p>
                <button
                  hlmBtn
                  variant="destructive"
                  size="sm"
                  type="button"
                  [disabled]="busy()"
                  (click)="withdraw()"
                >
                  {{ t('withdrawConfirm') }}
                </button>
                <button hlmBtn variant="ghost" size="sm" type="button" (click)="confirming.set('')">
                  {{ t('no') }}
                </button>
              } @else {
                <button
                  hlmBtn
                  variant="outline"
                  size="sm"
                  type="button"
                  [disabled]="busy()"
                  (click)="losesPlace() ? confirming.set(mine.playerId) : withdraw()"
                >
                  {{ t('withdraw') }}
                </button>
              }
            }
          } @else if (!started()) {
            @if (deadlinePassed()) {
              <p class="text-sm text-muted-foreground">{{ t('closed') }}</p>
            } @else {
              <button hlmBtn size="sm" type="button" [disabled]="busy()" (click)="signUp()">
                {{ t('signUp') }}
              </button>
              @if (confirmed().length >= match().signupLimit) {
                <p class="text-sm text-muted-foreground">{{ t('full') }}</p>
              }
            }
          }
        </div>
      }
      @if (error()) {
        <app-api-error [error]="error()" />
      }
      <details [open]="expanded()">
        <summary class="min-h-8 cursor-pointer content-center text-sm text-muted-foreground">
          {{
            started()
              ? t('countPlayed', { count: confirmed().length })
              : t('count', { count: confirmed().length, limit: match().signupLimit })
          }}
          @if (waiting().length) {
            · {{ t('waitingCount', { count: waiting().length }) }}
          }
        </summary>
        @if (manages() && started()) {
          <p class="text-sm text-muted-foreground">{{ t('correctHint') }}</p>
        }
        @for (group of groups(); track group.key) {
          @if (group.signups.length) {
            @if (group.key === 'waiting') {
              <h3 class="mt-2 text-sm font-medium">{{ t('waiting') }}</h3>
            }
            <ol class="flex flex-col" [attr.data-testid]="group.key">
              @for (signup of group.signups; track signup.playerId) {
                @let name = signup.name ?? t('formerPlayer');
                <li class="flex min-h-8 flex-wrap items-center gap-x-2 gap-y-1 py-0.5">
                  <span class="w-6 shrink-0 text-right text-sm text-muted-foreground tabular-nums"
                    >{{ $index + 1 }}.</span
                  >
                  <span class="min-w-0 flex-1 wrap-anywhere">
                    {{ name }}
                    @if (signup.me) {
                      <span class="text-sm text-muted-foreground">({{ t('me') }})</span>
                    }
                  </span>
                  @if (manages()) {
                    @if (removing() === signup.playerId) {
                      <button
                        hlmBtn
                        variant="destructive"
                        size="sm"
                        type="button"
                        [disabled]="busy()"
                        [attr.aria-label]="t('removeConfirmName', { name })"
                        (click)="remove(signup)"
                      >
                        {{ t('removeConfirm') }}
                      </button>
                      <button
                        hlmBtn
                        variant="ghost"
                        size="sm"
                        type="button"
                        (click)="removing.set('')"
                      >
                        {{ t('no') }}
                      </button>
                    } @else {
                      @if (started() ? group.key === 'waiting' : waiting().length) {
                        <button
                          hlmBtn
                          variant="ghost"
                          size="icon-sm"
                          type="button"
                          [disabled]="busy()"
                          [attr.aria-label]="
                            t(group.key === 'waiting' ? 'moveUpName' : 'moveDownName', { name })
                          "
                          [title]="t(group.key === 'waiting' ? 'moveUp' : 'moveDown')"
                          (click)="move(signup, group.key === 'waiting')"
                        >
                          <ng-icon
                            [name]="group.key === 'waiting' ? 'lucideArrowUp' : 'lucideArrowDown'"
                            aria-hidden="true"
                          />
                        </button>
                      }
                      <button
                        hlmBtn
                        variant="ghost"
                        size="icon-sm"
                        type="button"
                        [disabled]="busy()"
                        [attr.aria-label]="t('removeName', { name })"
                        [title]="t('remove')"
                        (click)="removing.set(signup.playerId)"
                      >
                        <ng-icon name="lucideX" aria-hidden="true" />
                      </button>
                    }
                  }
                </li>
              }
            </ol>
          }
        }
        @if (!match().signups.length) {
          <p class="text-sm text-muted-foreground">{{ t('nobody') }}</p>
        }
        @if (manages() && addable().length) {
          <div class="mt-2 flex items-end gap-2">
            <div class="flex min-w-0 flex-1 flex-col gap-1">
              <label class="text-sm" [for]="'add-' + match().id">{{ t('addLabel') }}</label>
              <select #player class="form-input" [id]="'add-' + match().id">
                @for (person of addable(); track person.id) {
                  <option class="bg-(--navy-950)" [value]="person.id">
                    {{ person.displayName }}
                  </option>
                }
              </select>
            </div>
            <button
              hlmBtn
              variant="outline"
              type="button"
              [disabled]="busy()"
              (click)="add(player.value)"
            >
              {{ t('add') }}
            </button>
          </div>
        }
      </details>
    </div>
  `,
})
export class MatchSignups {
  private readonly apollo = inject(Apollo);

  readonly match = input.required<GroupMatchFieldsFragment>();
  /** Players on the group's list. */
  readonly players = input<readonly GroupMember[]>([]);
  /** The signed-in user plays in the group and it is open. */
  readonly member = input(false);
  /** They also run it. */
  readonly manages = input(false);
  /** The names are shown from the start. */
  readonly expanded = input(false);
  readonly changed = output<GroupMatchListFieldsFragment>();

  protected readonly confirmed = computed(() =>
    this.match().signups.filter((signup) => signup.status === 'CONFIRMED'),
  );
  protected readonly waiting = computed(() =>
    this.match().signups.filter((signup) => signup.status === 'WAITLIST'),
  );
  protected readonly groups = computed(() => [
    { key: 'confirmed', signups: this.confirmed() },
    { key: 'waiting', signups: this.waiting() },
  ]);
  protected readonly mine = computed(() => this.match().signups.find((signup) => signup.me));
  /** Not signed up yet; also those with accounts, who may have let an admin know after the deadline. */
  protected readonly addable = computed(() => {
    const signedUp = new Set(this.match().signups.map((signup) => signup.playerId));
    return this.players().filter((player) => !signedUp.has(player.id));
  });

  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);
  /** The signed-in user's player while they are asked whether to withdraw. */
  protected readonly confirming = signal('');
  /** The player an admin is asked about. */
  protected readonly removing = signal('');

  protected started(): boolean {
    return new Date(this.match().startsAt).getTime() <= Date.now();
  }

  protected deadlinePassed(): boolean {
    return new Date(this.match().signupDeadline).getTime() <= Date.now();
  }

  /** Coming back may be impossible or only at the end of the waiting list. */
  protected losesPlace(): boolean {
    return this.deadlinePassed() || this.waiting().length > 0;
  }

  protected signUp(): void {
    this.run(
      this.apollo
        .mutate({
          mutation: SignUpForGroupMatchDocument,
          fetchPolicy: 'no-cache',
          variables: { matchId: this.match().id },
        })
        .pipe(map((result) => result.data?.signUpForGroupMatch)),
    );
  }

  protected withdraw(): void {
    this.run(
      this.apollo
        .mutate({
          mutation: WithdrawFromGroupMatchDocument,
          fetchPolicy: 'no-cache',
          variables: { matchId: this.match().id },
        })
        .pipe(map((result) => result.data?.withdrawFromGroupMatch)),
    );
  }

  protected add(playerId: string): void {
    this.run(
      this.apollo
        .mutate({
          mutation: AddToGroupMatchDocument,
          fetchPolicy: 'no-cache',
          variables: { matchId: this.match().id, playerId },
        })
        .pipe(map((result) => result.data?.addToGroupMatch)),
    );
  }

  protected remove({ playerId }: Signup): void {
    this.run(
      this.apollo
        .mutate({
          mutation: RemoveFromGroupMatchDocument,
          fetchPolicy: 'no-cache',
          variables: { matchId: this.match().id, playerId },
        })
        .pipe(map((result) => result.data?.removeFromGroupMatch)),
    );
  }

  protected move({ playerId }: Signup, ontoList: boolean): void {
    this.run(
      this.apollo
        .mutate({
          mutation: MoveInGroupMatchDocument,
          fetchPolicy: 'no-cache',
          variables: { matchId: this.match().id, playerId, ontoList },
        })
        .pipe(map((result) => result.data?.moveInGroupMatch)),
    );
  }

  private run(change: Observable<GroupMatchListFieldsFragment | undefined>): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    change.subscribe({
      next: (matches) => {
        this.busy.set(false);
        this.confirming.set('');
        this.removing.set('');
        if (matches) {
          this.changed.emit(matches);
        }
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.error.set(error);
      },
    });
  }
}
