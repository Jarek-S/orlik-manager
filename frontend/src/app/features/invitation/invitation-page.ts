import { Component, effect, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map } from 'rxjs';
import { Session } from '../../core/auth/session';
import { AcceptInvitationDocument, InvitationDocument } from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';
import { AllowedText, cleanText, letterRequired } from '../../shared/user-text/user-text';

const MAX_NAME = 40;

/**
 * A personal invitation (`/invite/<token>`). A visitor sees only the group's name and signs in or registers, which
 * brings them back here; then they check the name they were added under and join. Somebody who already belongs to
 * the group goes straight to it.
 */
@Component({
  selector: 'app-invitation-page',
  imports: [TranslocoDirective, ReactiveFormsModule, RouterLink, HlmButton, AllowedText, ApiError],
  template: `
    <div *transloco="let t; prefix: 'invitation'" class="flex justify-center px-4 py-10">
      @if (invitation.isLoading()) {
        <p class="text-muted-foreground">{{ t('loading') }}</p>
      } @else if (invitation.error()) {
        <section class="glass-panel flex w-full max-w-md flex-col gap-4 p-6">
          <h1 class="text-2xl font-semibold">{{ t('failed') }}</h1>
          <app-api-error [error]="invitation.error()" />
          <a hlmBtn variant="outline" routerLink="/" class="self-start">{{ t('home') }}</a>
        </section>
      } @else if (invitation.value(); as invitation) {
        @if (!invitation.myGroupId) {
          <section
            aria-labelledby="invitation-title"
            class="glass-panel flex w-full max-w-md flex-col gap-5 p-6"
          >
            <div>
              <p class="text-muted-foreground">{{ t('title') }}</p>
              <h1 id="invitation-title" class="text-2xl font-semibold wrap-break-word">
                {{ invitation.groupName }}
              </h1>
            </div>
            @if (session.signedIn()) {
              <form class="flex flex-col gap-5" novalidate [formGroup]="form" (ngSubmit)="join()">
                <div class="flex flex-col gap-1">
                  <label for="invitation-name">{{ t('name') }}</label>
                  <input
                    id="invitation-name"
                    class="form-input"
                    appAllowedText="name"
                    autocomplete="nickname"
                    aria-describedby="invitation-name-hint"
                    formControlName="name"
                    [maxlength]="maxName"
                    [attr.aria-invalid]="name.touched && name.invalid"
                  />
                  <span
                    id="invitation-name-hint"
                    class="text-sm"
                    [class]="
                      name.touched && name.invalid ? 'text-destructive' : 'text-muted-foreground'
                    "
                    >{{ name.touched && name.invalid ? t('nameRequired') : t('nameHint') }}</span
                  >
                </div>
                @if (error()) {
                  <app-api-error [error]="error()" />
                }
                <button hlmBtn type="submit" class="self-start" [disabled]="joining()">
                  {{ joining() ? t('joining') : t('join') }}
                </button>
                @if (session.displayName(); as account) {
                  <p class="text-sm wrap-break-word text-muted-foreground">
                    {{ t('account', { account }) }}
                  </p>
                }
              </form>
            } @else {
              <p>{{ t('signInHint') }}</p>
              <button hlmBtn type="button" class="self-start" (click)="session.signIn()">
                {{ t('signIn') }}
              </button>
            }
          </section>
        }
      }
    </div>
  `,
})
export class InvitationPage {
  private readonly apollo = inject(Apollo);
  private readonly router = inject(Router);
  protected readonly session = inject(Session);

  /** Route parameter. */
  readonly token = input.required<string>();

  protected readonly maxName = MAX_NAME;
  protected readonly name = new FormControl('', {
    nonNullable: true,
    validators: [
      Validators.required,
      Validators.pattern(/\S/),
      letterRequired,
      Validators.maxLength(MAX_NAME),
    ],
  });
  protected readonly form = new FormGroup({ name: this.name });
  protected readonly joining = signal(false);
  protected readonly error = signal<unknown>(null);

  protected readonly invitation = rxResource({
    params: () => this.token(),
    stream: ({ params: token }) =>
      this.apollo
        .query({ query: InvitationDocument, variables: { token }, fetchPolicy: 'network-only' })
        .pipe(map((result) => result.data?.invitation ?? null)),
  });

  constructor() {
    effect(() => {
      const invitation = this.invitation.hasValue() ? this.invitation.value() : null;
      if (invitation?.myGroupId) {
        this.open(invitation.myGroupId);
      } else if (invitation?.playerName) {
        this.name.setValue(invitation.playerName);
      }
    });
  }

  protected join(): void {
    this.name.markAsTouched();
    if (this.name.invalid || this.joining()) {
      return;
    }
    this.joining.set(true);
    this.error.set(null);
    this.apollo
      .mutate({
        mutation: AcceptInvitationDocument,
        fetchPolicy: 'no-cache',
        variables: { token: this.token(), displayName: cleanText(this.name.value) },
      })
      .subscribe({
        next: (result) => {
          this.joining.set(false);
          if (result.data) {
            this.open(result.data.acceptInvitation);
          }
        },
        error: (error: unknown) => {
          this.joining.set(false);
          this.error.set(error);
        },
      });
  }

  /** The used link does not stay in the history. */
  private open(groupId: string): void {
    void this.router.navigate(['/groups', groupId], { replaceUrl: true });
  }
}
