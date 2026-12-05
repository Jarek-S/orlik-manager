import { Component, computed, input } from '@angular/core';
import { TranslocoDirective } from '@jsverse/transloco';
import type { QuickListFieldsFragment } from '../../core/graphql/generated';
import { teamLineups } from './teams';

/** The published teams as players see them: two columns with the names. */
@Component({
  selector: 'app-lineups',
  imports: [TranslocoDirective],
  template: `
    <section
      *transloco="let t; prefix: 'quickList.teams'"
      aria-labelledby="lineups-title"
      data-testid="lineups"
    >
      <h2 id="lineups-title" class="mb-2 text-lg font-semibold">{{ t('title') }}</h2>
      <div class="grid grid-cols-2 gap-3">
        @for (team of teams(); track team.side) {
          <div class="rounded-md bg-(--navy-950)/40 px-3 py-2">
            <h3 class="mb-1 font-semibold break-words">
              {{ team.name ?? t('defaultName', { n: team.number }) }}
              <span class="text-sm font-normal text-muted-foreground"
                >({{ team.members.length }})</span
              >
            </h3>
            @if (team.members.length) {
              <ul class="flex flex-col gap-0.5">
                @for (member of team.members; track member.id) {
                  <li class="break-words">{{ member.name }}</li>
                }
              </ul>
            } @else {
              <p class="text-sm text-muted-foreground">{{ t('empty') }}</p>
            }
          </div>
        }
      </div>
    </section>
  `,
})
export class Lineups {
  readonly list = input.required<QuickListFieldsFragment>();

  protected readonly teams = computed(() => teamLineups(this.list().match));
}
