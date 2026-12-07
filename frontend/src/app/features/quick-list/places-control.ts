import { Component, computed, inject, input, output, signal } from '@angular/core';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map } from 'rxjs';
import {
  type QuickListFieldsFragment,
  UpdateQuickListDocument,
} from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';

/** The API's range of places (`QuickListController`); a list created before the minimum may have fewer. */
const MIN_PLACES = 8;
const MAX_PLACES = 50;

/**
 * "8 / 10 places" next to the list. The organizer changes the number at once with − / + until the kick-off, without
 * opening the list's edit form: a bigger limit moves up the first who wait, a smaller one moves the last on the list
 * to the waiting list. The change gives the whole list back through `changed`.
 */
@Component({
  selector: 'app-places-control',
  imports: [TranslocoDirective, HlmButton, ApiError],
  host: { class: 'flex flex-col items-end gap-1' },
  template: `
    <span *transloco="let t; prefix: 'quickList'" class="flex items-center gap-1">
      @if (editable()) {
        <button
          hlmBtn
          variant="outline"
          size="icon-sm"
          type="button"
          [disabled]="busy() || limit() <= minPlaces"
          [attr.aria-label]="t('places.fewer')"
          (click)="change(limit() - 1)"
        >
          −
        </button>
      }
      <span class="text-sm font-normal text-muted-foreground" data-testid="places">
        {{ t('page.places', { confirmed: confirmed(), limit: limit() }) }}
      </span>
      @if (editable()) {
        <button
          hlmBtn
          variant="outline"
          size="icon-sm"
          type="button"
          [disabled]="busy() || limit() >= maxPlaces"
          [attr.aria-label]="t('places.more')"
          (click)="change(more())"
        >
          +
        </button>
      }
    </span>
    @if (error()) {
      <app-api-error class="text-sm font-normal" [error]="error()" />
    }
  `,
})
export class PlacesControl {
  private readonly apollo = inject(Apollo);

  readonly list = input.required<QuickListFieldsFragment>();
  readonly changed = output<QuickListFieldsFragment>();

  protected readonly minPlaces = MIN_PLACES;
  protected readonly maxPlaces = MAX_PLACES;
  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);

  protected readonly limit = computed(() => this.list().match.signupLimit);
  /** One more; a list below the minimum goes straight to it (the API takes nothing less). */
  protected readonly more = computed(() => Math.max(this.limit() + 1, MIN_PLACES));
  protected readonly confirmed = computed(
    () => this.list().match.signups.filter((signup) => signup.status === 'CONFIRMED').length,
  );
  /** Only the organizer, and only until the kick-off (the backend refuses later changes). */
  protected readonly editable = computed(
    () => this.list().organizer && new Date(this.list().match.startsAt).getTime() > Date.now(),
  );

  protected change(limit: number): void {
    if (this.busy()) {
      return;
    }
    const { token, repeatsWeekly, match } = this.list();
    this.busy.set(true);
    this.error.set(null);
    this.apollo
      .mutate({
        mutation: UpdateQuickListDocument,
        fetchPolicy: 'no-cache',
        variables: {
          input: {
            token,
            date: match.date,
            time: match.time.slice(0, 5),
            venue: match.venue,
            signupLimit: limit,
            note: match.note,
            repeatsWeekly,
          },
        },
      })
      .pipe(map((result) => result.data?.updateQuickList))
      .subscribe({
        next: (list) => {
          this.busy.set(false);
          if (list) {
            this.changed.emit(list);
          }
        },
        error: (error: unknown) => {
          this.busy.set(false);
          this.error.set(error);
        },
      });
  }
}
