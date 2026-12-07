import { Component, computed, inject, input } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { TranslocoDirective, TranslocoService } from '@jsverse/transloco';
import { HlmDatePickerImports } from '@spartan-ng/helm/date-picker';
import { HlmSelectImports } from '@spartan-ng/helm/select';
import { useCalendarLanguage } from '../../core/i18n/calendar-i18n';
import { AllowedText, cleanText, letterRequired } from '../../shared/user-text/user-text';
import { dayOf, formatDay, isoDate, KICK_OFF_TIMES, todayInPoland } from './match-date';

/** Text with something other than spaces. */
export function notBlank(control: AbstractControl<string>): ValidationErrors | null {
  return control.value.trim() ? null : { required: true };
}

export interface MatchDetailsValue {
  readonly date: Date | null;
  readonly time: string;
  readonly venue: string;
  readonly signupLimit: number;
  readonly note: string;
  readonly repeatsWeekly: boolean;
}

/** The controls of a list's details — the same when creating a list and when the organizer edits it. */
export function matchDetailsControls(
  value: MatchDetailsValue = {
    date: null,
    time: '20:00',
    venue: '',
    signupLimit: 14,
    note: '',
    repeatsWeekly: false,
  },
) {
  return {
    date: new FormControl<Date | null>(value.date, { validators: [Validators.required] }),
    time: new FormControl(value.time, { nonNullable: true, validators: [Validators.required] }),
    venue: new FormControl(value.venue, {
      nonNullable: true,
      validators: [notBlank, letterRequired, Validators.maxLength(120)],
    }),
    signupLimit: new FormControl(value.signupLimit, {
      nonNullable: true,
      validators: [Validators.required, Validators.min(8), Validators.max(50)],
    }),
    note: new FormControl(value.note, {
      nonNullable: true,
      validators: [Validators.maxLength(500)],
    }),
    repeatsWeekly: new FormControl(value.repeatsWeekly, { nonNullable: true }),
  };
}

export type MatchDetailsGroup = FormGroup<ReturnType<typeof matchDetailsControls>>;

/** The details as the API takes them (date as yyyy-mm-dd, texts cleaned, an empty note left out). */
export function matchDetailsInput(value: MatchDetailsValue) {
  return {
    date: isoDate(value.date!),
    time: value.time,
    venue: cleanText(value.venue),
    signupLimit: value.signupLimit,
    note: cleanText(value.note) || null,
    repeatsWeekly: value.repeatsWeekly,
  };
}

/**
 * Day, hour, place, number of places, note and "repeat weekly" in the form of the parent's group. Content (e.g. the
 * organizer's own name) goes between the number of places and the note. Field ids start with `idPrefix`, so two
 * forms can be on one page.
 */
@Component({
  selector: 'app-match-details-fields',
  imports: [
    TranslocoDirective,
    ReactiveFormsModule,
    HlmDatePickerImports,
    HlmSelectImports,
    AllowedText,
  ],
  host: { class: 'contents' },
  template: `
    <ng-container *transloco="let t; prefix: 'quickList'" [formGroup]="group()">
      <div class="grid grid-cols-1 gap-4 sm:grid-cols-[3fr_2fr]">
        <div class="flex flex-col gap-1">
          <label [for]="id('date')">{{ t('create.date') }}</label>
          <hlm-date-picker
            formControlName="date"
            autoCloseOnSelect
            align="start"
            [minDate]="firstDay"
            [maxDate]="lastDay"
            [formatDate]="formatDay()"
          >
            <hlm-date-picker-trigger
              [buttonId]="id('date')"
              [class]="fieldClass"
              [forceInvalid]="invalid('date')"
            >
              {{ t('create.pickDate') }}
            </hlm-date-picker-trigger>
          </hlm-date-picker>
          @if (invalid('date')) {
            <span class="text-sm text-destructive">{{ t('form.required') }}</span>
          }
        </div>
        <div class="flex flex-col gap-1">
          <label [for]="id('time')">{{ t('create.time') }}</label>
          <hlm-select formControlName="time">
            <hlm-select-trigger
              [buttonId]="id('time')"
              [class]="fieldClass + ' data-[size=default]:h-auto'"
              [forceInvalid]="invalid('time')"
            >
              <hlm-select-value />
            </hlm-select-trigger>
            <hlm-select-content *hlmSelectPortal class="max-h-72">
              <hlm-select-group>
                @for (time of times; track time) {
                  <hlm-select-item [value]="time">{{ time }}</hlm-select-item>
                }
              </hlm-select-group>
            </hlm-select-content>
          </hlm-select>
          @if (invalid('time')) {
            <span class="text-sm text-destructive">{{ t('form.required') }}</span>
          }
        </div>
      </div>

      <div class="flex flex-col gap-1">
        <label [for]="id('venue')">{{ t('create.venue') }}</label>
        <input
          class="form-input"
          formControlName="venue"
          appAllowedText="line"
          maxlength="120"
          autocomplete="off"
          [id]="id('venue')"
          [placeholder]="t('create.venuePlaceholder')"
          [attr.aria-invalid]="invalid('venue')"
          [attr.aria-describedby]="invalid('venue') ? id('venue-error') : null"
        />
        @if (invalid('venue')) {
          <span class="text-sm text-destructive" [id]="id('venue-error')">{{
            group().controls.venue.hasError('letter') ? t('form.letter') : t('form.required')
          }}</span>
        }
      </div>

      <div class="flex flex-col gap-1">
        <label [for]="id('limit')">{{ t('create.limit') }}</label>
        <input
          class="form-input w-28"
          type="number"
          min="8"
          max="50"
          formControlName="signupLimit"
          [id]="id('limit')"
          [attr.aria-describedby]="id('limit-hint')"
          [attr.aria-invalid]="invalid('signupLimit')"
        />
        <span
          class="text-sm"
          [id]="id('limit-hint')"
          [class.text-destructive]="invalid('signupLimit')"
        >
          {{ invalid('signupLimit') ? t('form.limitRange') : t('create.limitHint') }}
        </span>
      </div>

      <ng-content />

      <div class="flex flex-col gap-1">
        <label [for]="id('note')">{{ t('create.note') }}</label>
        <textarea
          class="form-input"
          rows="2"
          maxlength="500"
          formControlName="note"
          appAllowedText="lines"
          [id]="id('note')"
        ></textarea>
      </div>

      <div class="flex items-start gap-3">
        <input
          type="checkbox"
          class="mt-1 size-4 accent-(--stadium-accent)"
          formControlName="repeatsWeekly"
          [id]="id('repeats')"
          [attr.aria-describedby]="id('repeats-hint')"
        />
        <div>
          <label [for]="id('repeats')">{{ t('create.repeatsWeekly') }}</label>
          <p class="text-sm text-muted-foreground" [id]="id('repeats-hint')">
            {{ t('create.repeatsWeeklyHint') }}
          </p>
        </div>
      </div>
    </ng-container>
  `,
})
export class MatchDetailsFields {
  private readonly lang = toSignal(inject(TranslocoService).langChanges$, { initialValue: 'pl' });

  readonly group = input.required<MatchDetailsGroup>();
  readonly idPrefix = input('ql');

  /** Days before today (Polish time) and more than a year ahead cannot be picked — the backend refuses them. */
  protected readonly firstDay = dayOf(todayInPoland());
  protected readonly lastDay = new Date(
    this.firstDay.getFullYear() + 1,
    this.firstDay.getMonth(),
    this.firstDay.getDate(),
  );
  protected readonly times = KICK_OFF_TIMES;
  protected readonly formatDay = computed(() => {
    const lang = this.lang();
    return (day: Date) => formatDay(day, lang);
  });
  protected readonly fieldClass =
    'h-auto w-full rounded-md border-input bg-(--navy-950)/60 px-3 py-2 text-base font-normal dark:bg-(--navy-950)/60 dark:hover:bg-(--navy-950)/80';

  constructor() {
    useCalendarLanguage();
  }

  protected id(field: string): string {
    return `${this.idPrefix()}-${field}`;
  }

  protected invalid(name: keyof MatchDetailsGroup['controls']): boolean {
    const control = this.group().controls[name];
    return control.invalid && control.touched;
  }
}
