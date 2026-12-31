import { Component, computed, DOCUMENT, inject, input, output, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormGroup, ReactiveFormsModule } from '@angular/forms';
import { TranslocoDirective, TranslocoService } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map, type Observable } from 'rxjs';
import {
  CloseQuickListSignupsDocument,
  type QuickListFieldsFragment,
  RenewQuickListOrganizerLinkDocument,
  UpdateQuickListDocument,
} from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';
import { CopyLink } from '../../shared/copy-link/copy-link';
import { touchScreen } from '../../shared/device';
import { QrCode } from '../../shared/qr-code/qr-code';
import { organizerLink, playerLink } from './links';
import { dayOf, formatMatchDate } from '../../shared/match-time/match-date';
import {
  MatchDetailsFields,
  matchDetailsControls,
  matchDetailsInput,
} from './match-details-fields';
import { SelectorChooser } from './selector-chooser';

/**
 * What the organizer does with the list (the browser manages it — `QuickList.organizer`): send the link to the
 * players, close or open the sign-ups, change the details, choose who picks the teams and get a new organizer link. Adding people (the page's sign-up form, without limits
 * for the organizer) and removing entries are on the page itself. Each change gives the whole list back through
 * `changed`.
 */
@Component({
  selector: 'app-organizer-panel',
  imports: [
    TranslocoDirective,
    ReactiveFormsModule,
    HlmButton,
    ApiError,
    CopyLink,
    QrCode,
    MatchDetailsFields,
    SelectorChooser,
  ],
  templateUrl: './organizer-panel.html',
})
export class OrganizerPanel {
  private readonly apollo = inject(Apollo);
  private readonly document = inject(DOCUMENT);
  private readonly origin = this.document.location.origin;
  private readonly transloco = inject(TranslocoService);
  private readonly lang = toSignal(this.transloco.langChanges$, {
    initialValue: this.transloco.getActiveLang(),
  });

  readonly list = input.required<QuickListFieldsFragment>();
  /** The match has started: the list cannot be changed any more. */
  readonly started = input(false);
  /** The match is over (a list that does not repeat, until it expires). */
  readonly played = input(false);
  readonly changed = output<QuickListFieldsFragment>();

  /** A phone shares the link; a computer also shows it as a QR code to scan from the screen. */
  protected readonly touchScreen = touchScreen(this.document.defaultView);

  /** The link for players: copied on a computer, shared on a phone (its share sheet). */
  protected readonly link = computed(() => playerLink(this.origin, this.list().token));
  protected readonly shareTitle = computed(() => {
    const match = this.list().match;
    return `${match.venue} — ${formatMatchDate(match.startsAt, this.lang())}`;
  });

  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);

  protected readonly editing = signal(false);
  protected readonly editForm = new FormGroup(matchDetailsControls());

  protected readonly confirmingRenewal = signal(false);
  /** The new organizer link — shown once, like after creating the list. */
  protected readonly renewedLink = signal<string | null>(null);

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
