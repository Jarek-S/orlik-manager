import { Component, inject, input, signal } from '@angular/core';
import { Router } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { LeaveGroupDocument } from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';

/** For a member other than the owner: leaves the group after a confirmation and goes back to their groups. */
@Component({
  selector: 'app-leave-group',
  imports: [TranslocoDirective, HlmButton, ApiError],
  template: `
    <ng-container *transloco="let t; prefix: 'groups.leave'">
      @if (confirming()) {
        <div class="flex flex-wrap items-center gap-2 pt-2">
          <p class="w-full text-sm">{{ t('question') }}</p>
          @if (error()) {
            <app-api-error class="w-full" [error]="error()" />
          }
          <button
            hlmBtn
            variant="destructive"
            size="sm"
            type="button"
            [disabled]="busy()"
            (click)="leave()"
          >
            {{ t('confirm') }}
          </button>
          <button hlmBtn variant="ghost" size="sm" type="button" (click)="confirming.set(false)">
            {{ t('cancel') }}
          </button>
        </div>
      } @else {
        <button
          hlmBtn
          variant="ghost"
          size="sm"
          type="button"
          class="-ml-3 text-destructive"
          (click)="confirming.set(true)"
        >
          {{ t('action') }}
        </button>
      }
    </ng-container>
  `,
})
export class LeaveGroup {
  private readonly apollo = inject(Apollo);
  private readonly router = inject(Router);

  readonly groupId = input.required<string>();

  protected readonly confirming = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);

  protected leave(): void {
    this.busy.set(true);
    this.error.set(null);
    this.apollo
      .mutate({
        mutation: LeaveGroupDocument,
        fetchPolicy: 'no-cache',
        variables: { groupId: this.groupId() },
      })
      .subscribe({
        next: () => void this.router.navigate(['/'], { replaceUrl: true }),
        error: (error: unknown) => {
          this.busy.set(false);
          this.error.set(error);
        },
      });
  }
}
