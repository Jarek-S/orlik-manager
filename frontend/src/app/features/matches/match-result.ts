import { Component, computed, inject, input, output, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import {
  type GroupMatchFieldsFragment,
  type GroupMatchListFieldsFragment,
  SetGroupMatchScoreDocument,
} from './matches.generated';
import { ApiError } from '../../shared/api-error/api-error';

const MAX_GOALS = 99;

/**
 * The result of a match: everybody in the group sees it; the selector and whoever runs the group ({@link enters})
 * type it in, correct it or remove it once the match has started.
 */
@Component({
  selector: 'app-match-result',
  imports: [TranslocoDirective, ReactiveFormsModule, HlmButton, ApiError],
  host: { class: 'block' },
  template: `
    <ng-container *transloco="let t">
      @if (editing()) {
        <form
          class="flex flex-col gap-2"
          [attr.aria-label]="t('matches.result.title')"
          [formGroup]="form"
          (ngSubmit)="save()"
        >
          <div class="grid max-w-sm grid-cols-2 items-end gap-3">
            @for (team of teams(); track team.control) {
              <div class="flex min-w-0 flex-col gap-1">
                <label class="text-sm wrap-anywhere" [for]="team.control + '-' + match().id">{{
                  team.name ?? t('teams.defaultName', { n: team.number })
                }}</label>
                <input
                  class="form-input"
                  type="number"
                  inputmode="numeric"
                  min="0"
                  [max]="maxGoals"
                  [id]="team.control + '-' + match().id"
                  [formControlName]="team.control"
                  [attr.aria-invalid]="invalid(team.control)"
                  [attr.aria-describedby]="
                    invalid(team.control) ? 'result-error-' + match().id : null
                  "
                />
              </div>
            }
          </div>
          @if (invalid('home') || invalid('away')) {
            <p class="text-sm text-destructive" [id]="'result-error-' + match().id">
              {{ t('matches.result.invalid', { max: maxGoals }) }}
            </p>
          }
          @if (error()) {
            <app-api-error [error]="error()" />
          }
          <div class="flex flex-wrap gap-2">
            <button hlmBtn size="sm" type="submit" [disabled]="busy()">
              {{ t('matches.save') }}
            </button>
            @if (match().score) {
              <button
                hlmBtn
                variant="outline"
                size="sm"
                type="button"
                [disabled]="busy()"
                (click)="send(null)"
              >
                {{ t('matches.result.remove') }}
              </button>
            }
            <button hlmBtn variant="ghost" size="sm" type="button" (click)="editing.set(false)">
              {{ t('matches.cancel') }}
            </button>
          </div>
        </form>
      } @else {
        <div class="flex flex-wrap items-center gap-x-3 gap-y-1">
          @if (match().score; as score) {
            <p class="min-w-0 wrap-anywhere" data-testid="score">
              <span class="sr-only">{{ t('matches.result.title') }}: </span>
              {{ teams()[0].name ?? t('teams.defaultName', { n: 1 }) }}
              <strong class="mx-1 text-lg whitespace-nowrap"
                >{{ score.home }}:{{ score.away }}</strong
              >
              {{ teams()[1].name ?? t('teams.defaultName', { n: 2 }) }}
            </p>
          }
          @if (enters()) {
            <button hlmBtn variant="outline" size="sm" type="button" (click)="edit()">
              {{ t(match().score ? 'matches.result.change' : 'matches.result.enter') }}
            </button>
          }
        </div>
      }
    </ng-container>
  `,
})
export class MatchResult {
  private readonly apollo = inject(Apollo);

  readonly match = input.required<GroupMatchFieldsFragment>();
  /** The signed-in user may type the result in, and the match has started. */
  readonly enters = input(false);
  readonly changed = output<GroupMatchListFieldsFragment>();

  protected readonly maxGoals = MAX_GOALS;
  protected readonly editing = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);
  /** Without names while the teams are not published: the API gives none then. */
  protected readonly teams = computed(() => {
    const name = (side: 'HOME' | 'AWAY') =>
      this.match().teams.find((team) => team.side === side)?.name ?? null;
    return [
      { control: 'home' as const, number: 1, name: name('HOME') },
      { control: 'away' as const, number: 2, name: name('AWAY') },
    ];
  });
  protected readonly form = new FormGroup({ home: goals(), away: goals() });

  protected edit(): void {
    const score = this.match().score;
    this.form.reset({ home: score?.home ?? null, away: score?.away ?? null });
    this.error.set(null);
    this.editing.set(true);
  }

  protected invalid(name: 'home' | 'away'): boolean {
    const control = this.form.controls[name];
    return control.touched && control.dirty && control.invalid;
  }

  protected save(): void {
    this.form.markAllAsTouched();
    this.form.markAllAsDirty();
    const { home, away } = this.form.getRawValue();
    if (this.form.valid && home !== null && away !== null) {
      this.send({ home, away });
    }
  }

  /** `null` takes the result back. */
  protected send(score: { home: number; away: number } | null): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.apollo
      .mutate({
        mutation: SetGroupMatchScoreDocument,
        fetchPolicy: 'no-cache',
        variables: { matchId: this.match().id, score },
      })
      .subscribe({
        next: ({ data }) => {
          this.busy.set(false);
          if (data) {
            this.editing.set(false);
            this.changed.emit(data.setGroupMatchScore);
          }
        },
        error: (error: unknown) => {
          this.busy.set(false);
          this.error.set(error);
        },
      });
  }
}

function goals() {
  return new FormControl<number | null>(null, [
    Validators.required,
    Validators.min(0),
    Validators.max(MAX_GOALS),
    Validators.pattern(/^\d+$/),
  ]);
}
