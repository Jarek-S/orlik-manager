import { Component, DOCUMENT, effect, inject, signal, untracked, viewChild } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { TranslocoDirective, TranslocoService } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { Session } from '../../core/auth/session';
import { CreateQuickListDocument } from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';
import { CopyLink } from '../../shared/copy-link/copy-link';
import { AllowedText, cleanText, letterRequired } from '../../shared/user-text/user-text';
import { HumanCheck } from '../../shared/human-check/human-check';
import { organizerLink, playerLink } from './links';
import { formatMatchDate } from '../../shared/match-time/match-date';
import {
  MatchDetailsFields,
  matchDetailsControls,
  matchDetailsInput,
} from './match-details-fields';

interface Created {
  readonly playerLink: string;
  /** The place and the date, the title shared with the link on a phone. */
  readonly shareTitle: string;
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
    AllowedText,
    TranslocoDirective,
    ReactiveFormsModule,
    RouterLink,
    HlmButton,
    MatchDetailsFields,
    ApiError,
    CopyLink,
    HumanCheck,
  ],
  templateUrl: './create-quick-list.html',
})
export class CreateQuickList {
  private readonly apollo = inject(Apollo);
  private readonly origin = inject(DOCUMENT).location.origin;
  private readonly transloco = inject(TranslocoService);
  protected readonly session = inject(Session);
  private readonly humanCheck = viewChild(HumanCheck);

  protected readonly form = new FormGroup({
    details: new FormGroup(matchDetailsControls()),
    organizerName: new FormControl('', {
      nonNullable: true,
      validators: [letterRequired, Validators.maxLength(40)],
    }),
  });

  protected readonly saving = signal(false);

  protected readonly error = signal<unknown>(null);
  protected readonly waitingForCheck = signal(false);
  protected readonly created = signal<Created | null>(null);

  constructor() {
    // Sent before the human check passed: send once it has
    effect(() => {
      if (this.waitingForCheck() && this.humanCheck()?.token()) {
        untracked(() => this.submit());
      }
    });
  }

  protected submit(): void {
    this.form.markAllAsTouched();
    const humanCheck = this.humanCheck();
    const token = humanCheck?.token();
    if (this.form.invalid || this.saving()) {
      this.waitingForCheck.set(false);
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
            ...matchDetailsInput(value.details),
            organizerName: cleanText(value.organizerName) || null,
            humanCheck: token,
          },
        },
      })
      .subscribe({
        next: (result) => {
          this.saving.set(false);
          const data = result.data?.createQuickList;
          if (data) {
            const match = data.list.match;
            const date = formatMatchDate(match.startsAt, this.transloco.getActiveLang());
            this.created.set({
              token: data.list.token,
              playerLink: playerLink(this.origin, data.list.token),
              shareTitle: `${match.venue} — ${date}`,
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
