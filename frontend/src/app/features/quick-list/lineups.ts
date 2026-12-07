import { Component, computed, input, type TemplateRef } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { TranslocoDirective } from '@jsverse/transloco';
import type { QuickListFieldsFragment } from '../../core/graphql/generated';
import { PersonName } from './person-name';
import { type Signup, teamLineups } from './teams';

/**
 * The teams in two columns: what players see once they are published, and the organizer's second view of them.
 * People on the list who are in no team yet come below, so nobody on the list disappears from the page.
 */
@Component({
  selector: 'app-lineups',
  imports: [TranslocoDirective, NgTemplateOutlet, PersonName],
  template: `
    <section
      *transloco="let t; prefix: 'quickList.teams'"
      [attr.aria-labelledby]="titled() ? 'lineups-title' : null"
      [attr.aria-label]="titled() ? null : t('title')"
      class="flex flex-col gap-3"
      data-testid="lineups"
    >
      @if (titled()) {
        <h2 id="lineups-title" class="text-lg font-semibold">{{ t('title') }}</h2>
      }
      <div class="grid grid-cols-2 gap-3">
        @for (team of teams(); track team.side) {
          <div class="min-w-0 rounded-md bg-(--navy-950)/40 px-3 py-2">
            <h3 class="mb-2 border-b border-white/15 pb-2 font-semibold break-words">
              {{ team.name ?? t('defaultName', { n: team.number }) }}
              <span class="text-sm font-normal text-muted-foreground"
                >({{ team.members.length }})</span
              >
            </h3>
            @if (team.members.length) {
              <ul class="flex flex-col gap-0.5">
                @for (member of team.members; track member.id) {
                  <li class="flex items-center justify-between gap-x-2">
                    <app-person-name class="flex-1" [name]="member.name" />
                    <ng-container
                      *ngTemplateOutlet="actions() ?? null; context: { $implicit: member }"
                    />
                  </li>
                }
              </ul>
            } @else {
              <p class="text-sm text-muted-foreground">{{ t('empty') }}</p>
            }
          </div>
        }
      </div>
      @if (unassigned().length) {
        <div class="rounded-md bg-(--navy-950)/40 px-3 py-2" data-testid="unassigned">
          <h3 class="mb-2 border-b border-white/15 pb-2 font-semibold">
            {{ t('unassigned') }}
            <span class="text-sm font-normal text-muted-foreground"
              >({{ unassigned().length }})</span
            >
          </h3>
          <ul class="flex flex-col gap-0.5">
            @for (member of unassigned(); track member.id) {
              <li class="flex items-center justify-between gap-x-2">
                <app-person-name class="flex-1" [name]="member.name" />
                <ng-container
                  *ngTemplateOutlet="actions() ?? null; context: { $implicit: member }"
                />
              </li>
            }
          </ul>
        </div>
      }
    </section>
  `,
})
export class Lineups {
  readonly list = input.required<QuickListFieldsFragment>();
  /** With its own heading; without one where a switch above already names the view. */
  readonly titled = input(true);
  /** Buttons next to each person (withdrawing one's own entry), from the page. */
  readonly actions = input<TemplateRef<{ $implicit: Signup }> | null>(null);

  protected readonly teams = computed(() => teamLineups(this.list().match));
  protected readonly unassigned = computed(() =>
    this.list().match.signups.filter(
      (signup) => signup.status === 'CONFIRMED' && signup.team === null,
    ),
  );
}
