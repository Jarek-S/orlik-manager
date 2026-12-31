import { Component, inject, input, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { TranslocoDirective } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucidePencil } from '@ng-icons/lucide';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map } from 'rxjs';
import { GroupPitchesDocument, type PitchFieldsFragment } from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';
import { PitchForm } from './pitch-form';

/** The pitches a group plays on: folded away and fetched when first opened. Whoever runs the group changes them. */
@Component({
  selector: 'app-group-pitches',
  imports: [TranslocoDirective, HlmButton, NgIcon, ApiError, PitchForm],
  providers: [provideIcons({ lucidePencil })],
  host: { class: 'block' },
  template: `
    <details
      #details
      *transloco="let t; prefix: 'groups.pitches'"
      class="border-t border-white/15 py-2"
      data-testid="pitches"
      (toggle)="opened.set(opened() || details.open)"
    >
      <summary class="min-h-8 cursor-pointer content-center text-sm text-muted-foreground">
        {{ t('title') }}
      </summary>
      @if (pitches.isLoading()) {
        <p class="py-1 text-sm text-muted-foreground">{{ t('loading') }}</p>
      } @else if (pitches.error()) {
        <app-api-error [error]="pitches.error()" />
      } @else if (pitches.value(); as list) {
        @if (!list.length) {
          <p class="py-1 text-sm text-muted-foreground">
            {{ t(manages() ? 'emptyManager' : 'empty') }}
          </p>
        }
        <ul class="flex flex-col">
          @for (pitch of list; track pitch.id) {
            <li class="border-t border-white/15 py-2">
              @if (manages() && editing() === pitch.id) {
                <app-pitch-form
                  [groupId]="groupId()"
                  [pitch]="pitch"
                  (changed)="show($event)"
                  (closed)="editing.set(null)"
                />
              } @else {
                <div class="flex min-h-8 items-center gap-3">
                  <div class="min-w-0 flex-1">
                    <p class="wrap-break-word">{{ pitch.name }}</p>
                    <p class="text-sm wrap-break-word text-muted-foreground">
                      {{ t('surfaces.' + pitch.surface)
                      }}{{ pitch.address ? ' · ' + pitch.address : '' }}
                    </p>
                  </div>
                  @if (manages()) {
                    <button
                      hlmBtn
                      variant="ghost"
                      size="icon-sm"
                      type="button"
                      class="shrink-0"
                      [attr.aria-label]="t('editName', { name: pitch.name })"
                      (click)="editing.set(pitch.id)"
                    >
                      <ng-icon name="lucidePencil" aria-hidden="true" />
                    </button>
                  }
                </div>
              }
            </li>
          }
        </ul>
        @if (manages()) {
          @if (editing() === 'new') {
            <app-pitch-form
              [groupId]="groupId()"
              (changed)="show($event)"
              (closed)="editing.set(null)"
            />
          } @else {
            <button
              hlmBtn
              variant="outline"
              size="sm"
              type="button"
              class="mt-1"
              (click)="editing.set('new')"
            >
              {{ t('add') }}
            </button>
          }
        }
      }
    </details>
  `,
})
export class GroupPitches {
  private readonly apollo = inject(Apollo);

  readonly groupId = input.required<string>();
  /** The signed-in user runs the group and it is open. */
  readonly manages = input(false);

  /** Opened at least once. */
  protected readonly opened = signal(false);
  protected readonly pitches = rxResource({
    params: () => (this.opened() ? this.groupId() : undefined),
    stream: ({ params: groupId }) =>
      this.apollo
        .query({
          query: GroupPitchesDocument,
          variables: { groupId },
          fetchPolicy: 'network-only',
        })
        .pipe(map((result): readonly PitchFieldsFragment[] => result.data?.groupPitches ?? [])),
  });
  /** Whose form is open: a pitch's id or `new`. */
  protected readonly editing = linkedSignal<string, string | null>({
    source: this.groupId,
    computation: () => null,
  });

  protected show(pitches: readonly PitchFieldsFragment[]): void {
    this.pitches.set(pitches);
  }
}
