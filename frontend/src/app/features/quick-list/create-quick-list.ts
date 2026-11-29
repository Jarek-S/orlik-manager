import { Component, DOCUMENT, inject, signal, viewChild } from '@angular/core';
import {
  AbstractControl,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { RouterLink } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { CreateQuickListDocument } from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';
import { CopyLink } from '../../shared/copy-link/copy-link';
import { HumanCheck } from '../../shared/human-check/human-check';
import { organizerLink, playerLink } from './links';
import { todayInPoland } from './match-date';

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

  protected readonly today = todayInPoland();
  protected readonly form = new FormGroup({
    date: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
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
    repeatsWeekly: new FormControl(false, { nonNullable: true }),
  });

  protected readonly saving = signal(false);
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
            date: value.date,
            time: value.time,
            venue: value.venue.trim(),
            signupLimit: value.signupLimit,
            note: value.note.trim() || null,
            repeatsWeekly: value.repeatsWeekly,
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
