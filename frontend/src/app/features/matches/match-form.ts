import { Component, computed, inject, input, type OnInit, output, signal } from '@angular/core';
import { rxResource, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map, type Observable } from 'rxjs';
import {
  CancelGroupMatchDocument,
  CreateGroupMatchDocument,
  DeleteGroupMatchDocument,
  type GroupMatchFieldsFragment,
  type GroupMatchListFieldsFragment,
  UpdateGroupMatchDocument,
} from './matches.generated';
import { GroupPitchesDocument } from '../groups/pitches.generated';
import { ApiError } from '../../shared/api-error/api-error';
import { dayOf, isoDate } from '../../shared/match-time/match-date';
import { MatchTimeFields } from '../../shared/match-time/match-time-fields';
import { AllowedText, cleanText, letterRequired } from '../../shared/user-text/user-text';

/** The API's limits (`GroupMatchController.GroupMatchInput`). */
const TEAM_SIZES = [4, 5, 6, 7, 8, 9, 10, 11];
const MAX_PLACES = 50;
const MAX_VENUE = 120;
const MAX_NOTE = 500;
const MAX_REASON = 200;

/** When sign-ups may end, in hours before the kick-off. */
const DEADLINES = [0, 1, 2, 3, 6, 12, 24, 48, 72];

/**
 * For whoever runs the group: plans a match, or changes, calls off or (while nobody is
 * signed up) deletes the given one. Every change gives the group's
 * matches back through {@link changed} and ends with {@link closed}.
 */
@Component({
  selector: 'app-match-form',
  imports: [
    TranslocoDirective,
    ReactiveFormsModule,
    HlmButton,
    AllowedText,
    ApiError,
    MatchTimeFields,
  ],
  host: { class: 'block' },
  template: `
    <form
      *transloco="let t; prefix: 'matches'"
      class="flex flex-col gap-4 rounded-md border border-white/15 bg-white/5 p-3"
      novalidate
      [attr.aria-label]="match() ? t('edit') : t('add')"
      [formGroup]="form"
      (ngSubmit)="save()"
    >
      <app-match-time-fields
        [date]="form.controls.date"
        [time]="form.controls.time"
        [idPrefix]="idPrefix"
      />
      @if (pitches.error()) {
        <app-api-error [error]="pitches.error()" />
      }
      @if (places().length) {
        <div class="flex flex-col gap-1">
          <label [for]="id('pitch')">{{ t('place') }}</label>
          <select class="form-input" formControlName="pitchId" [id]="id('pitch')">
            @for (pitch of places(); track pitch.id) {
              <option class="bg-(--navy-950)" [value]="pitch.id">{{ pitch.name }}</option>
            }
            <option class="bg-(--navy-950)" value="">{{ t('otherPlace') }}</option>
          </select>
        </div>
      }
      @if (!form.controls.pitchId.value) {
        <div class="flex flex-col gap-1">
          <label [for]="id('venue')">{{ t(places().length ? 'venue' : 'place') }}</label>
          <input
            class="form-input"
            formControlName="venue"
            appAllowedText="line"
            autocomplete="off"
            [id]="id('venue')"
            [maxlength]="maxVenue"
            [placeholder]="t('venuePlaceholder')"
            [attr.aria-invalid]="invalid('venue')"
            [attr.aria-describedby]="id('venue-error')"
          />
          <p
            class="text-sm text-destructive empty:hidden"
            [id]="id('venue-error')"
            aria-live="polite"
          >
            {{ invalid('venue') ? t('venueRequired') : '' }}
          </p>
        </div>
      }
      <div class="grid grid-cols-1 gap-4 sm:grid-cols-2">
        <div class="flex flex-col gap-1">
          <label [for]="id('size')">{{ t('playersPerTeam') }}</label>
          <select class="form-input" formControlName="playersPerTeam" [id]="id('size')">
            @for (size of teamSizes; track size) {
              <option class="bg-(--navy-950)" [ngValue]="size">
                {{ t('teams', { count: size }) }}
              </option>
            }
          </select>
        </div>
        <div class="flex flex-col gap-1">
          <label [for]="id('limit')">{{ t('limit') }}</label>
          <input
            class="form-input"
            type="number"
            inputmode="numeric"
            formControlName="signupLimit"
            [id]="id('limit')"
            [min]="minPlaces()"
            [max]="maxPlaces"
            [attr.aria-invalid]="invalid('signupLimit')"
            [attr.aria-describedby]="id('limit-hint')"
          />
          <span
            class="text-sm"
            [id]="id('limit-hint')"
            [class.text-destructive]="invalid('signupLimit')"
            [class.text-muted-foreground]="!invalid('signupLimit')"
          >
            {{ t('limitHint', { min: minPlaces(), max: maxPlaces }) }}
          </span>
        </div>
      </div>
      <div class="flex items-center gap-3">
        <input
          type="checkbox"
          class="size-4 accent-(--stadium-accent)"
          formControlName="withGoalkeeper"
          [id]="id('goalkeeper')"
        />
        <label [for]="id('goalkeeper')">{{ t('withGoalkeeper') }}</label>
      </div>
      <div class="flex flex-col gap-1">
        <label [for]="id('deadline')">{{ t('signupsUntil') }}</label>
        <select class="form-input" formControlName="signupsEndHoursBefore" [id]="id('deadline')">
          @for (hours of deadlines(); track hours) {
            <option class="bg-(--navy-950)" [ngValue]="hours">
              {{ hours ? t('hoursBefore', { hours }) : t('untilKickOff') }}
            </option>
          }
        </select>
      </div>
      <div class="flex flex-col gap-1">
        <label [for]="id('note')">{{ t('note') }}</label>
        <textarea
          class="form-input"
          rows="2"
          formControlName="note"
          appAllowedText="lines"
          [id]="id('note')"
          [maxlength]="maxNote"
        ></textarea>
      </div>
      @if (error()) {
        <app-api-error [error]="error()" />
      }
      <div class="flex flex-wrap items-center gap-2">
        @if (confirming() === 'cancel') {
          <div class="flex w-full flex-col gap-1">
            <p class="text-sm">{{ t('cancelMatchQuestion') }}</p>
            <label class="text-sm" [for]="id('reason')">{{ t('cancelMatchReason') }}</label>
            <textarea
              class="form-input"
              rows="2"
              appAllowedText="lines"
              [formControl]="reason"
              [id]="id('reason')"
              [maxlength]="maxReason"
              [placeholder]="t('cancelMatchReasonPlaceholder')"
            ></textarea>
          </div>
          <button
            hlmBtn
            variant="destructive"
            size="sm"
            type="button"
            [disabled]="busy()"
            (click)="cancelMatch()"
          >
            {{ t('cancelMatchConfirm') }}
          </button>
          <button hlmBtn variant="ghost" size="sm" type="button" (click)="confirming.set(null)">
            {{ t('deleteCancel') }}
          </button>
        } @else if (confirming() === 'delete') {
          <p class="w-full text-sm">{{ t('deleteQuestion') }}</p>
          <button
            hlmBtn
            variant="destructive"
            size="sm"
            type="button"
            [disabled]="busy()"
            (click)="delete()"
          >
            {{ t('deleteConfirm') }}
          </button>
          <button hlmBtn variant="ghost" size="sm" type="button" (click)="confirming.set(null)">
            {{ t('deleteCancel') }}
          </button>
        } @else {
          <button hlmBtn size="sm" type="submit" [disabled]="busy() || pitches.isLoading()">
            {{ match() ? t('save') : t('submit') }}
          </button>
          <button hlmBtn variant="ghost" size="sm" type="button" (click)="closed.emit()">
            {{ t('cancel') }}
          </button>
          @if (match(); as match) {
            <div class="ml-auto flex flex-wrap gap-2">
              <button
                hlmBtn
                variant="ghost"
                size="sm"
                type="button"
                class="text-destructive"
                (click)="confirming.set('cancel')"
              >
                {{ t('cancelMatch') }}
              </button>
              @if (!match.signups.length) {
                <button
                  hlmBtn
                  variant="ghost"
                  size="sm"
                  type="button"
                  class="text-destructive"
                  (click)="confirming.set('delete')"
                >
                  {{ t('delete') }}
                </button>
              }
            </div>
          }
        }
      </div>
    </form>
  `,
})
export class MatchForm implements OnInit {
  private readonly apollo = inject(Apollo);

  readonly groupId = input.required<string>();
  /** The match to change; without one the form plans a new match. */
  readonly match = input<GroupMatchFieldsFragment | null>(null);
  readonly changed = output<GroupMatchListFieldsFragment>();
  readonly closed = output<void>();

  protected readonly idPrefix = 'match';
  protected readonly teamSizes = TEAM_SIZES;
  protected readonly maxPlaces = MAX_PLACES;
  protected readonly maxVenue = MAX_VENUE;
  protected readonly maxNote = MAX_NOTE;
  protected readonly maxReason = MAX_REASON;

  /** Two full teams. */
  protected readonly minPlaces = signal(14);

  protected readonly form = new FormGroup({
    date: new FormControl<Date | null>(null, { validators: [Validators.required] }),
    time: new FormControl('20:00', { nonNullable: true, validators: [Validators.required] }),
    /** Empty: the place is typed in ({@link venue}, disabled with a pitch). */
    pitchId: new FormControl('', { nonNullable: true }),
    venue: new FormControl('', {
      nonNullable: true,
      validators: [
        Validators.required,
        Validators.pattern(/\S/),
        letterRequired,
        Validators.maxLength(MAX_VENUE),
      ],
    }),
    playersPerTeam: new FormControl(7, { nonNullable: true }),
    signupLimit: new FormControl<number | null>(14, {
      validators: [
        Validators.required,
        Validators.pattern(/^\d+$/),
        Validators.max(MAX_PLACES),
        (control) => (control.value < this.minPlaces() ? { min: true } : null),
      ],
    }),
    withGoalkeeper: new FormControl(true, { nonNullable: true }),
    signupsEndHoursBefore: new FormControl(0, { nonNullable: true }),
    note: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(MAX_NOTE)] }),
  });
  protected readonly pitches = rxResource({
    params: () => this.groupId(),
    stream: ({ params: groupId }) =>
      this.apollo
        .query({
          query: GroupPitchesDocument,
          variables: { groupId },
          fetchPolicy: 'network-only',
        })
        .pipe(
          map((result) => {
            const pitches = result.data?.groupPitches ?? [];
            if (!this.match() && this.form.controls.pitchId.pristine && pitches.length) {
              this.form.controls.pitchId.setValue(pitches[0].id);
            }
            return pitches;
          }),
        ),
  });
  /** The group's pitches, and the match's own one also when it has left the group's list. */
  protected readonly places = computed((): readonly { id: string; name: string }[] => {
    const pitches = this.pitches.hasValue() ? this.pitches.value() : [];
    const match = this.match();
    return match?.pitchId && !pitches.some((pitch) => pitch.id === match.pitchId)
      ? [{ id: match.pitchId, name: match.venue }, ...pitches]
      : pitches;
  });
  protected readonly deadlines = computed(() => {
    const own = this.match()?.signupsEndHoursBefore ?? 0;
    return DEADLINES.includes(own) ? DEADLINES : [...DEADLINES, own].sort((a, b) => a - b);
  });

  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);
  /** What the user is asked about. */
  protected readonly confirming = signal<'cancel' | 'delete' | null>(null);
  /** Why the match is called off; for everybody in the group to see. */
  protected readonly reason = new FormControl('', { nonNullable: true });

  constructor() {
    const { pitchId, venue, playersPerTeam, signupLimit } = this.form.controls;
    pitchId.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe((pitch) => (pitch ? venue.disable() : venue.enable()));
    playersPerTeam.valueChanges.pipe(takeUntilDestroyed()).subscribe((players) => {
      const followed = signupLimit.value === this.minPlaces();
      this.minPlaces.set(2 * players);
      if (followed) {
        signupLimit.setValue(2 * players);
      } else {
        signupLimit.updateValueAndValidity();
      }
    });
  }

  ngOnInit(): void {
    const match = this.match();
    if (match) {
      this.form.setValue({
        date: dayOf(match.date),
        time: match.time.slice(0, 5),
        pitchId: match.pitchId ?? '',
        venue: match.pitchId ? '' : match.venue,
        playersPerTeam: match.playersPerTeam,
        signupLimit: match.signupLimit,
        withGoalkeeper: match.withGoalkeeper,
        signupsEndHoursBefore: match.signupsEndHoursBefore,
        note: match.note ?? '',
      });
    }
  }

  protected save(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.busy()) {
      return;
    }
    const value = this.form.getRawValue();
    const values = {
      date: isoDate(value.date!),
      time: value.time,
      pitchId: value.pitchId || null,
      venue: value.pitchId ? null : cleanText(value.venue),
      playersPerTeam: value.playersPerTeam,
      withGoalkeeper: value.withGoalkeeper,
      signupLimit: value.signupLimit!,
      signupsEndHoursBefore: value.signupsEndHoursBefore,
      note: cleanText(value.note) || null,
    };
    const match = this.match();
    const fetchPolicy = 'no-cache';
    this.run(
      match
        ? this.apollo
            .mutate({
              mutation: UpdateGroupMatchDocument,
              fetchPolicy,
              variables: { matchId: match.id, input: values },
            })
            .pipe(map((result) => result.data?.updateGroupMatch))
        : this.apollo
            .mutate({
              mutation: CreateGroupMatchDocument,
              fetchPolicy,
              variables: { groupId: this.groupId(), input: values },
            })
            .pipe(map((result) => result.data?.createGroupMatch)),
    );
  }

  protected cancelMatch(): void {
    this.run(
      this.apollo
        .mutate({
          mutation: CancelGroupMatchDocument,
          fetchPolicy: 'no-cache',
          variables: { matchId: this.match()!.id, reason: cleanText(this.reason.value) || null },
        })
        .pipe(map((result) => result.data?.cancelGroupMatch)),
    );
  }

  protected delete(): void {
    this.run(
      this.apollo
        .mutate({
          mutation: DeleteGroupMatchDocument,
          fetchPolicy: 'no-cache',
          variables: { matchId: this.match()!.id },
        })
        .pipe(map((result) => result.data?.deleteGroupMatch)),
    );
  }

  private run(change: Observable<GroupMatchListFieldsFragment | undefined>): void {
    this.busy.set(true);
    this.error.set(null);
    change.subscribe({
      next: (matches) => {
        this.busy.set(false);
        if (matches) {
          this.changed.emit(matches);
          this.closed.emit();
        }
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.error.set(error);
      },
    });
  }

  protected id(field: string): string {
    return `${this.idPrefix}-${field}`;
  }

  protected invalid(name: 'venue' | 'signupLimit'): boolean {
    const control = this.form.controls[name];
    return control.touched && control.invalid;
  }
}
