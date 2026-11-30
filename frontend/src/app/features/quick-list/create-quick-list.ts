import { Component, computed, DOCUMENT, inject, signal, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { RouterLink } from '@angular/router';
import { TranslocoDirective, TranslocoService } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { HlmDatePickerImports } from '@spartan-ng/helm/date-picker';
import { HlmSelectImports } from '@spartan-ng/helm/select';
import { Apollo } from 'apollo-angular';
import { CreateQuickListDocument } from '../../core/graphql/generated';
import { useCalendarLanguage } from '../../core/i18n/calendar-i18n';
import { ApiError } from '../../shared/api-error/api-error';
import { CopyLink } from '../../shared/copy-link/copy-link';
import { HumanCheck } from '../../shared/human-check/human-check';
import { organizerLink, playerLink } from './links';
import { dayOf, formatDay, isoDate, KICK_OFF_TIMES, todayInPoland } from './match-date';

/** Text with something other than spaces. */
function notBlank(control: AbstractControl<string>): ValidationErrors | null {
  return control.value.trim() ? null : { required: true };
}

interface Created {
  readonly playerLink: string;
  readonly organizerLink: string;
  readonly token: string;
}

/**
 * A new quick list without an account. After creating it shows both links once — the organizer link cannot be
 * shown again, so the page says so; this browser manages the list anyway (cookie).
 */
@Component({
  selector: 'app-create-quick-list',
  imports: [
    TranslocoDirective,
    ReactiveFormsModule,
    RouterLink,
    HlmButton,
    HlmDatePickerImports,
    HlmSelectImports,
    ApiError,
    CopyLink,
    HumanCheck,
  ],
  templateUrl: './create-quick-list.html',
})
export class CreateQuickList {
  private readonly apollo = inject(Apollo);
  private readonly origin = inject(DOCUMENT).location.origin;
  private readonly humanCheck = viewChild(HumanCheck);

  private readonly lang = toSignal(inject(TranslocoService).langChanges$, { initialValue: 'pl' });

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
  protected readonly form = new FormGroup({
    date: new FormControl<Date | null>(null, { validators: [Validators.required] }),
    time: new FormControl('20:00', { nonNullable: true, validators: [Validators.required] }),
    venue: new FormControl('', {
      nonNullable: true,
      validators: [notBlank, Validators.maxLength(120)],
    }),
    signupLimit: new FormControl(12, {
      nonNullable: true,
      validators: [Validators.required, Validators.min(2), Validators.max(50)],
    }),
    note: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(500)] }),
    organizerName: new FormControl('', {
      nonNullable: true,
      validators: [Validators.maxLength(40)],
    }),
    repeatsWeekly: new FormControl(false, { nonNullable: true }),
  });

  protected readonly saving = signal(false);

  constructor() {
    useCalendarLanguage();
  }

  protected readonly error = signal<unknown>(null);
  protected readonly waitingForCheck = signal(false);
  protected readonly created = signal<Created | null>(null);

  protected invalid(name: keyof typeof this.form.controls): boolean {
    const control = this.form.controls[name];
    return control.invalid && control.touched;
  }

  protected submit(): void {
    this.form.markAllAsTouched();
    const humanCheck = this.humanCheck();
    const token = humanCheck?.token();
    if (this.form.invalid || this.saving()) {
      return;
    }
    if (!token) {
      this.waitingForCheck.set(true);
      return;
    }
    const value = this.form.getRawValue();
    this.saving.set(true);
    this.error.set(null);
    this.waitingForCheck.set(false);
    this.apollo
      .mutate({
        mutation: CreateQuickListDocument,
        fetchPolicy: 'no-cache',
        variables: {
          input: {
            date: isoDate(value.date!),
            time: value.time,
            venue: value.venue.trim(),
            signupLimit: value.signupLimit,
            note: value.note.trim() || null,
            repeatsWeekly: value.repeatsWeekly,
            organizerName: value.organizerName.trim() || null,
            humanCheck: token,
          },
        },
      })
      .subscribe({
        next: (result) => {
          this.saving.set(false);
          const data = result.data?.createQuickList;
          if (data) {
            this.created.set({
              token: data.list.token,
              playerLink: playerLink(this.origin, data.list.token),
              organizerLink: organizerLink(this.origin, data.organizerToken),
            });
          }
        },
        error: (error: unknown) => {
          this.saving.set(false);
          this.error.set(error);
          humanCheck?.reset();
        },
      });
  }
}
