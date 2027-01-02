import { Component, computed, inject, input, output, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslocoDirective, type TranslocoService } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideTrash2 } from '@ng-icons/lucide';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map, type Observable } from 'rxjs';
import {
  AddGroupMatchGoalDocument,
  type GroupMatchFieldsFragment,
  type GroupMatchListFieldsFragment,
  RemoveGroupMatchGoalDocument,
  SetGroupMatchScoreDocument,
} from './matches.generated';
import { ApiError } from '../../shared/api-error/api-error';
import { type TeamSide } from '../../shared/teams/teams';

/**
 * Who scored and who assisted: everybody in the group sees it; the selector and whoever runs the group
 * ({@link enters}) record it once the match has started. The result is typed in apart from it, so they may differ.
 */
@Component({
  selector: 'app-match-goals',
  imports: [TranslocoDirective, ReactiveFormsModule, HlmButton, NgIcon, ApiError],
  providers: [provideIcons({ lucideTrash2 })],
  host: { class: 'block' },
  template: `
    <div *transloco="let t" class="flex flex-col gap-2">
      @if (editing()) {
        <p class="text-sm font-medium">{{ t('matches.goals.title') }}</p>
        @if (match().goals.length) {
          <ol class="flex flex-col" data-testid="goals-edited">
            @for (goal of match().goals; track goal.id) {
              @let scorer = goal.scorer.name ?? t('matches.signups.formerPlayer');
              <li class="flex items-center justify-between gap-2 text-sm">
                <span class="min-w-0 wrap-anywhere">
                  <span class="text-muted-foreground"
                    >{{
                      teams()[goal.side].name ??
                        t('teams.defaultName', { n: teams()[goal.side].number })
                    }}:</span
                  >
                  {{ describe(goal, t) }}
                </span>
                <button
                  hlmBtn
                  variant="ghost"
                  size="icon-sm"
                  type="button"
                  class="shrink-0"
                  [attr.aria-label]="t('matches.goals.remove', { name: scorer })"
                  [disabled]="busy()"
                  (click)="remove(goal.id)"
                >
                  <ng-icon name="lucideTrash2" aria-hidden="true" />
                </button>
              </li>
            }
          </ol>
        }
        <form
          class="flex flex-col gap-3"
          [attr.aria-label]="t('matches.goals.title')"
          [formGroup]="form"
          (ngSubmit)="add()"
        >
          <div class="grid gap-3 sm:grid-cols-2">
            <div class="flex min-w-0 flex-col gap-1">
              <label class="text-sm" [for]="'scorer-' + match().id">{{
                t('matches.goals.scorer')
              }}</label>
              <select
                class="form-input"
                formControlName="scorerId"
                [id]="'scorer-' + match().id"
                [attr.aria-invalid]="invalid('scorerId')"
                [attr.aria-describedby]="invalid('scorerId') ? 'goal-error-' + match().id : null"
                (change)="scorerChosen()"
              >
                <option class="bg-(--navy-950)" value="">{{ t('matches.goals.choose') }}</option>
                @for (player of players(); track player.playerId) {
                  <option class="bg-(--navy-950)" [value]="player.playerId">
                    {{ player.name ?? t('matches.signups.formerPlayer') }}
                  </option>
                }
              </select>
            </div>
            <div class="flex min-w-0 flex-col gap-1">
              <label class="text-sm" [for]="'side-' + match().id">{{
                t('matches.goals.team')
              }}</label>
              <select
                class="form-input"
                formControlName="side"
                [id]="'side-' + match().id"
                [attr.aria-invalid]="invalid('side')"
                [attr.aria-describedby]="invalid('side') ? 'goal-error-' + match().id : null"
              >
                <option class="bg-(--navy-950)" value="">{{ t('matches.goals.choose') }}</option>
                @for (side of sides; track side) {
                  <option class="bg-(--navy-950)" [value]="side">
                    {{ teams()[side].name ?? t('teams.defaultName', { n: teams()[side].number }) }}
                  </option>
                }
              </select>
            </div>
            @if (!form.controls.ownGoal.value) {
              <div class="flex min-w-0 flex-col gap-1">
                <label class="text-sm" [for]="'assist-' + match().id">{{
                  t('matches.goals.assist')
                }}</label>
                <select class="form-input" formControlName="assistId" [id]="'assist-' + match().id">
                  <option class="bg-(--navy-950)" value="">
                    {{ t('matches.goals.noAssist') }}
                  </option>
                  @for (player of players(); track player.playerId) {
                    @if (player.playerId !== form.controls.scorerId.value) {
                      <option class="bg-(--navy-950)" [value]="player.playerId">
                        {{ player.name ?? t('matches.signups.formerPlayer') }}
                      </option>
                    }
                  }
                </select>
              </div>
            }
            <label class="flex items-center gap-3 self-end py-2 text-sm">
              <input
                type="checkbox"
                class="size-4 accent-(--stadium-accent)"
                formControlName="ownGoal"
                (change)="suggestTeam()"
              />
              {{ t('matches.goals.ownGoal') }}
            </label>
          </div>
          @if (invalid('scorerId') || invalid('side')) {
            <p class="text-sm text-destructive" [id]="'goal-error-' + match().id">
              {{ t('matches.goals.invalid') }}
            </p>
          }
          <div class="flex flex-wrap gap-2">
            <button hlmBtn size="sm" type="submit" [disabled]="busy()">
              {{ t('matches.goals.add') }}
            </button>
            <button hlmBtn variant="ghost" size="sm" type="button" (click)="close()">
              {{ t('matches.goals.done') }}
            </button>
          </div>
        </form>
      } @else {
        @if (match().goals.length) {
          <dl class="flex flex-col text-sm" data-testid="goals">
            @for (side of sides; track side) {
              @if (teams()[side].goals.length) {
                <div class="wrap-anywhere">
                  <dt class="inline text-muted-foreground">
                    {{ teams()[side].name ?? t('teams.defaultName', { n: teams()[side].number }) }}:
                  </dt>
                  <dd class="inline">
                    @for (goal of teams()[side].goals; track goal.id) {
                      {{ describe(goal, t) + ($last ? '' : ',') }}
                    }
                  </dd>
                </div>
              }
            }
          </dl>
        }
        @if (enters() && players().length) {
          <button
            hlmBtn
            variant="outline"
            size="sm"
            type="button"
            class="self-start"
            (click)="editing.set(true)"
          >
            {{ t(match().goals.length ? 'matches.goals.change' : 'matches.goals.enter') }}
          </button>
        }
      }
      @if (enters()) {
        @switch (compared()) {
          @case ('fewer') {
            <p class="text-sm text-muted-foreground">
              {{ t('matches.goals.fewer', { count: match().goals.length, total: total() }) }}
            </p>
          }
          @case ('different') {
            <div class="flex flex-wrap items-center gap-x-3 gap-y-1">
              <p class="text-sm">
                {{ t(match().score ? 'matches.goals.different' : 'matches.goals.noScore', sum()) }}
              </p>
              <button
                hlmBtn
                variant="outline"
                size="sm"
                type="button"
                [disabled]="busy()"
                (click)="setScore()"
              >
                {{ t('matches.goals.setScore', sum()) }}
              </button>
            </div>
          }
        }
        @if (error()) {
          <app-api-error [error]="error()" />
        }
      }
    </div>
  `,
})
export class MatchGoals {
  private readonly apollo = inject(Apollo);

  readonly match = input.required<GroupMatchFieldsFragment>();
  /** The signed-in user may record goals, and the match has started. */
  readonly enters = input(false);
  readonly changed = output<GroupMatchListFieldsFragment>();

  protected readonly sides = ['HOME', 'AWAY'] as const;
  protected readonly editing = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);
  /** Those on the list, not the ones who only waited. */
  protected readonly players = computed(() =>
    this.match().signups.filter((signup) => signup.status === 'CONFIRMED'),
  );
  /** Without names while the teams are not published: the API gives none then. */
  protected readonly teams = computed(() => {
    const team = (side: TeamSide, number: number) => ({
      number,
      name: this.match().teams.find((candidate) => candidate.side === side)?.name ?? null,
      goals: this.match().goals.filter((goal) => goal.side === side),
    });
    return { HOME: team('HOME', 1), AWAY: team('AWAY', 2) };
  });
  protected readonly sum = computed(() => ({
    home: this.teams().HOME.goals.length,
    away: this.teams().AWAY.goals.length,
  }));
  protected readonly total = computed(() => {
    const score = this.match().score;
    return score ? score.home + score.away : 0;
  });
  /** `fewer`: some goals are not recorded, which is fine; `different`: the result cannot be right, or is missing. */
  protected readonly compared = computed(() => {
    const { score, goals } = this.match();
    const { home, away } = this.sum();
    if (!goals.length || (score?.home === home && score.away === away)) {
      return 'same';
    }
    return score && home <= score.home && away <= score.away ? 'fewer' : 'different';
  });

  protected readonly form = new FormGroup({
    scorerId: new FormControl('', { nonNullable: true, validators: Validators.required }),
    side: new FormControl<TeamSide | ''>('', {
      nonNullable: true,
      validators: Validators.required,
    }),
    assistId: new FormControl('', { nonNullable: true }),
    ownGoal: new FormControl(false, { nonNullable: true }),
  });

  /** `Ania (asysta: Wojtek)` */
  protected describe(
    { scorer, assist, ownGoal }: GroupMatchFieldsFragment['goals'][number],
    t: TranslocoService['translate'],
  ): string {
    const name = (person: { name?: string | null }) =>
      person.name ?? t<string>('matches.signups.formerPlayer');
    if (ownGoal) {
      return `${name(scorer)} (${t<string>('matches.goals.own')})`;
    }
    return assist
      ? `${name(scorer)} (${t<string>('matches.goals.assisted', { name: name(assist) })})`
      : name(scorer);
  }

  protected invalid(name: 'scorerId' | 'side'): boolean {
    const control = this.form.controls[name];
    return control.touched && control.dirty && control.invalid;
  }

  protected scorerChosen(): void {
    const { scorerId, assistId } = this.form.controls;
    if (assistId.value === scorerId.value) {
      assistId.setValue('');
    }
    this.suggestTeam();
  }

  /** The scorer's team, or the other one for an own goal; left to choose when the teams are not picked. */
  protected suggestTeam(): void {
    const { scorerId, side, ownGoal } = this.form.controls;
    const team = this.players().find((player) => player.playerId === scorerId.value)?.team;
    if (team) {
      side.setValue(ownGoal.value ? (team === 'HOME' ? 'AWAY' : 'HOME') : team);
    }
  }

  protected close(): void {
    this.editing.set(false);
    this.form.reset();
    this.error.set(null);
  }

  protected add(): void {
    this.form.markAllAsTouched();
    this.form.markAllAsDirty();
    const { scorerId, side, assistId, ownGoal } = this.form.getRawValue();
    if (!scorerId || !side) {
      return;
    }
    this.run(
      this.apollo
        .mutate({
          mutation: AddGroupMatchGoalDocument,
          fetchPolicy: 'no-cache',
          variables: {
            matchId: this.match().id,
            goal: { side, scorerId, assistId: ownGoal ? null : assistId || null, ownGoal },
          },
        })
        .pipe(map(({ data }) => data?.addGroupMatchGoal)),
      () => this.form.reset(),
    );
  }

  protected remove(goalId: string): void {
    this.run(
      this.apollo
        .mutate({
          mutation: RemoveGroupMatchGoalDocument,
          fetchPolicy: 'no-cache',
          variables: { matchId: this.match().id, goalId },
        })
        .pipe(map(({ data }) => data?.removeGroupMatchGoal)),
    );
  }

  /** The result as the recorded goals give it. */
  protected setScore(): void {
    this.run(
      this.apollo
        .mutate({
          mutation: SetGroupMatchScoreDocument,
          fetchPolicy: 'no-cache',
          variables: { matchId: this.match().id, score: this.sum() },
        })
        .pipe(map(({ data }) => data?.setGroupMatchScore)),
    );
  }

  private run(
    change: Observable<GroupMatchListFieldsFragment | undefined>,
    done?: () => void,
  ): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    change.subscribe({
      next: (matches) => {
        this.busy.set(false);
        done?.();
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
