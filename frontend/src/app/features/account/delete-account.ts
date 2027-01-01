import { Component, computed, inject, input, output, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { DeleteAccountDocument } from './me.generated';
import { MyGroupsDocument } from '../groups/my-groups.generated';
import { ApiError } from '../../shared/api-error/api-error';

interface OwnedGroup {
  readonly id: string;
  readonly name: string;
}

/**
 * Deletes the signed-in user's account for good, after they type their e-mail address. An owner of any group, also a
 * closed one, sees instead which groups to hand over or delete first.
 */
@Component({
  selector: 'app-delete-account',
  imports: [TranslocoDirective, HlmButton, RouterLink, ApiError],
  template: `
    <ng-container *transloco="let t; prefix: 'account.delete'">
      @if (!asking()) {
        <button
          hlmBtn
          variant="ghost"
          size="sm"
          type="button"
          class="-ml-3 text-destructive"
          [disabled]="busy()"
          (click)="ask()"
        >
          {{ t('action') }}
        </button>
        @if (error()) {
          <app-api-error [error]="error()" />
        }
      } @else if (owned().length) {
        <div data-testid="owned-groups">
          <p class="text-sm">{{ t('ownerFirst') }}</p>
          <ul class="my-2 list-disc pl-5">
            @for (group of owned(); track group.id) {
              <li class="wrap-break-word">
                <a class="underline" [routerLink]="['/groups', group.id]">{{ group.name }}</a>
              </li>
            }
          </ul>
          <button hlmBtn variant="ghost" size="sm" type="button" (click)="cancel()">
            {{ t('close') }}
          </button>
        </div>
      } @else {
        <form class="flex flex-wrap items-center gap-2" (submit)="delete($event)">
          <p class="w-full text-sm">{{ t('question') }}</p>
          <label class="flex w-full items-start gap-2 text-sm">
            <input
              type="checkbox"
              class="mt-0.5 size-4 shrink-0 accent-(--stadium-accent)"
              aria-describedby="remove-names-hint"
              [checked]="removeNames()"
              (change)="removeNames.set($any($event.target).checked)"
            />
            {{ t('removeNames') }}
          </label>
          <p id="remove-names-hint" class="w-full pl-6 text-sm text-muted-foreground">
            {{ t('removeNamesHint') }}
          </p>
          @if (email(); as email) {
            <label for="delete-account-email" class="w-full text-sm wrap-break-word">
              {{ t('typeEmail', { email }) }}
            </label>
            <input
              id="delete-account-email"
              class="form-input w-full"
              inputmode="email"
              autocomplete="off"
              autocapitalize="none"
              spellcheck="false"
              [value]="typedEmail()"
              (input)="typedEmail.set($any($event.target).value)"
            />
          }
          @if (error()) {
            <app-api-error class="w-full" [error]="error()" />
          }
          <button
            hlmBtn
            variant="destructive"
            size="sm"
            type="submit"
            [disabled]="busy() || !confirmed()"
          >
            {{ t('confirm') }}
          </button>
          <button
            hlmBtn
            variant="ghost"
            size="sm"
            type="button"
            [disabled]="busy()"
            (click)="cancel()"
          >
            {{ t('cancel') }}
          </button>
        </form>
      }
    </ng-container>
  `,
})
export class DeleteAccount {
  private readonly apollo = inject(Apollo);

  /** `null` when the identity provider gave none: then the button alone confirms. */
  readonly email = input.required<string | null>();
  readonly deleted = output<void>();

  protected readonly asking = signal(false);
  protected readonly owned = signal<readonly OwnedGroup[]>([]);
  protected readonly removeNames = signal(false);
  protected readonly typedEmail = signal('');
  protected readonly confirmed = computed(() => {
    const email = this.email();
    return !email || this.typedEmail().trim().toLowerCase() === email.toLowerCase();
  });
  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);

  /** First asks the API about the groups: the user may have just handed one over. */
  protected ask(): void {
    this.busy.set(true);
    this.error.set(null);
    this.apollo.query({ query: MyGroupsDocument, fetchPolicy: 'network-only' }).subscribe({
      next: (result) => {
        this.busy.set(false);
        this.owned.set((result.data?.myGroups ?? []).filter((group) => group.myRole === 'OWNER'));
        this.asking.set(true);
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  protected cancel(): void {
    this.asking.set(false);
    this.removeNames.set(false);
    this.typedEmail.set('');
    this.error.set(null);
  }

  protected delete(event: Event): void {
    event.preventDefault();
    if (this.busy() || !this.confirmed()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.apollo
      .mutate({
        mutation: DeleteAccountDocument,
        fetchPolicy: 'no-cache',
        variables: { removeNames: this.removeNames() },
      })
      .subscribe({
        next: () => this.deleted.emit(),
        error: (error: unknown) => this.fail(error),
      });
  }

  private fail(error: unknown): void {
    this.busy.set(false);
    this.error.set(error);
  }
}
