import { Component, DOCUMENT, inject, input, output, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map, type Observable } from 'rxjs';
import {
  AddToQuickListDocument,
  CloseQuickListSignupsDocument,
  type QuickListFieldsFragment,
  RenewQuickListOrganizerLinkDocument,
  UpdateQuickListDocument,
} from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';
import { CopyLink } from '../../shared/copy-link/copy-link';
import { organizerLink } from './links';
import { dayOf } from './match-date';
import {
  MatchDetailsFields,
  matchDetailsControls,
  matchDetailsInput,
  notBlank,
} from './match-details-fields';

/**
 * What the organizer does with the list (the browser manages it — `QuickList.organizer`): add a person by name,
 * close or open the sign-ups, change the details and get a new organizer link. Removing entries is at the entries
 * themselves, on the page. Each change gives the whole list back through `changed`.
 */
@Component({
  selector: 'app-organizer-panel',
  imports: [
    TranslocoDirective,
    ReactiveFormsModule,
    HlmButton,
    ApiError,
    CopyLink,
    MatchDetailsFields,
  ],
  templateUrl: './organizer-panel.html',
})
export class OrganizerPanel {
  private readonly apollo = inject(Apollo);
  private readonly origin = inject(DOCUMENT).location.origin;

  readonly list = input.required<QuickListFieldsFragment>();
  /** The match has started: the list cannot be changed any more. */
  readonly started = input(false);
  readonly changed = output<QuickListFieldsFragment>();

  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);

  protected readonly name = new FormControl('', {
    nonNullable: true,
    validators: [notBlank, Validators.maxLength(40)],
  });
  protected readonly addForm = new FormGroup({ name: this.name });

  protected readonly editing = signal(false);
  protected readonly editForm = new FormGroup(matchDetailsControls());

  protected readonly confirmingRenewal = signal(false);
  /** The new organizer link — shown once, like after creating the list. */
  protected readonly renewedLink = signal<string | null>(null);

  protected add(): void {
    if (this.name.invalid) {
      this.name.markAsTouched();
      return;
    }
    this.run(
      this.apollo
        .mutate({
          mutation: AddToQuickListDocument,
          fetchPolicy: 'no-cache',
          variables: { token: this.list().token, name: this.name.value.trim() },
        })
        .pipe(map((result) => result.data?.addToQuickList)),
      () => this.name.reset(),
    );
  }

  protected closeSignups(closed: boolean): void {
    this.run(
      this.apollo
        .mutate({
          mutation: CloseQuickListSignupsDocument,
          fetchPolicy: 'no-cache',
          variables: { token: this.list().token, closed },
        })
        .pipe(map((result) => result.data?.closeQuickListSignups)),
    );
  }

  protected startEditing(): void {
    const list = this.list();
    this.editForm.reset({
      date: dayOf(list.match.date),
      time: list.match.time.slice(0, 5),
      venue: list.match.venue,
      signupLimit: list.match.signupLimit,
      note: list.match.note ?? '',
      repeatsWeekly: list.repeatsWeekly,
    });
    this.error.set(null);
    this.editing.set(true);
  }

  protected save(): void {
    this.editForm.markAllAsTouched();
    if (this.editForm.invalid) {
      return;
    }
    this.run(
      this.apollo
        .mutate({
          mutation: UpdateQuickListDocument,
          fetchPolicy: 'no-cache',
          variables: {
            input: { token: this.list().token, ...matchDetailsInput(this.editForm.getRawValue()) },
          },
        })
        .pipe(map((result) => result.data?.updateQuickList)),
      () => this.editing.set(false),
    );
  }

  protected renew(): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.apollo
      .mutate({
        mutation: RenewQuickListOrganizerLinkDocument,
        fetchPolicy: 'no-cache',
        variables: { token: this.list().token },
      })
      .subscribe({
        next: (result) => {
          this.busy.set(false);
          this.confirmingRenewal.set(false);
          const token = result.data?.renewQuickListOrganizerLink;
          if (token) {
            this.renewedLink.set(organizerLink(this.origin, token));
          }
        },
        error: (error: unknown) => {
          this.busy.set(false);
          this.error.set(error);
        },
      });
  }

  private run(operation: Observable<QuickListFieldsFragment | undefined>, done?: () => void): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    operation.subscribe({
      next: (list) => {
        this.busy.set(false);
        if (list) {
          this.changed.emit(list);
        }
        done?.();
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.error.set(error);
      },
    });
  }
}
