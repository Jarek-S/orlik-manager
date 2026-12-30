import { Component, computed, inject, input, output, signal } from '@angular/core';
import { Router } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map, type Observable } from 'rxjs';
import {
  CloseGroupDocument,
  DeleteGroupDocument,
  type GroupFieldsFragment,
  ReopenGroupDocument,
} from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';

/**
 * For the owner: closes the group after a confirmation; a closed one is opened again or, after typing its name,
 * deleted for good.
 */
@Component({
  selector: 'app-close-group',
  imports: [TranslocoDirective, HlmButton, ApiError],
  template: `
    <ng-container *transloco="let t; prefix: 'groups.close'">
      @if (confirming() && group().closedAt) {
        <form class="flex flex-wrap items-center gap-2 pt-2" (submit)="delete($event)">
          <p class="w-full text-sm">{{ t('deleteQuestion') }}</p>
          <label for="delete-group-name" class="w-full text-sm wrap-break-word">
            {{ t('typeName', { name: group().name }) }}
          </label>
          <input
            id="delete-group-name"
            class="form-input w-full"
            autocomplete="off"
            [value]="typedName()"
            (input)="typedName.set($any($event.target).value)"
          />
          @if (error()) {
            <app-api-error class="w-full" [error]="error()" />
          }
          <button
            hlmBtn
            variant="destructive"
            size="sm"
            type="submit"
            [disabled]="busy() || !nameMatches()"
          >
            {{ t('deleteConfirm') }}
          </button>
          <button hlmBtn variant="ghost" size="sm" type="button" (click)="ask(false)">
            {{ t('cancel') }}
          </button>
        </form>
      } @else if (confirming()) {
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
            (click)="close()"
          >
            {{ t('confirm') }}
          </button>
          <button hlmBtn variant="ghost" size="sm" type="button" (click)="ask(false)">
            {{ t('cancel') }}
          </button>
        </div>
      } @else if (group().closedAt) {
        <div class="flex flex-wrap items-center gap-2 pt-2">
          @if (error()) {
            <app-api-error class="w-full" [error]="error()" />
          }
          <button
            hlmBtn
            variant="outline"
            size="sm"
            type="button"
            [disabled]="busy()"
            (click)="reopen()"
          >
            {{ t('reopen') }}
          </button>
          <button
            hlmBtn
            variant="ghost"
            size="sm"
            type="button"
            class="text-destructive"
            [disabled]="busy()"
            (click)="ask(true)"
          >
            {{ t('delete') }}
          </button>
        </div>
      } @else {
        <button
          hlmBtn
          variant="ghost"
          size="sm"
          type="button"
          class="-ml-3 text-destructive"
          (click)="ask(true)"
        >
          {{ t('action') }}
        </button>
      }
    </ng-container>
  `,
})
export class CloseGroup {
  private readonly apollo = inject(Apollo);
  private readonly router = inject(Router);

  readonly group = input.required<GroupFieldsFragment>();
  /** The group closed or opened again. */
  readonly changed = output<GroupFieldsFragment>();

  /** Asking before closing an open group or deleting a closed one. */
  protected readonly confirming = signal(false);
  protected readonly typedName = signal('');
  protected readonly nameMatches = computed(() => this.typedName().trim() === this.group().name);
  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);

  protected ask(confirming: boolean): void {
    this.confirming.set(confirming);
    this.typedName.set('');
    this.error.set(null);
  }

  protected close(): void {
    this.run(
      this.apollo
        .mutate({
          mutation: CloseGroupDocument,
          fetchPolicy: 'no-cache',
          variables: { groupId: this.group().id },
        })
        .pipe(map((result) => result.data?.closeGroup)),
      (group) => this.show(group),
    );
  }

  protected reopen(): void {
    this.run(
      this.apollo
        .mutate({
          mutation: ReopenGroupDocument,
          fetchPolicy: 'no-cache',
          variables: { groupId: this.group().id },
        })
        .pipe(map((result) => result.data?.reopenGroup)),
      (group) => this.show(group),
    );
  }

  protected delete(event: Event): void {
    event.preventDefault();
    if (this.busy() || !this.nameMatches()) {
      return;
    }
    this.run(
      this.apollo.mutate({
        mutation: DeleteGroupDocument,
        fetchPolicy: 'no-cache',
        variables: { groupId: this.group().id },
      }),
      () => void this.router.navigate(['/'], { replaceUrl: true }),
    );
  }

  private show(group: GroupFieldsFragment | undefined): void {
    this.ask(false);
    if (group) {
      this.changed.emit(group);
    }
  }

  private run<T>(change: Observable<T>, done: (result: T) => void): void {
    this.busy.set(true);
    this.error.set(null);
    change.subscribe({
      next: (result) => {
        this.busy.set(false);
        done(result);
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.error.set(error);
      },
    });
  }
}
