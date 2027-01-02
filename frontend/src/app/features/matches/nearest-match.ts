import { Component, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { Apollo } from 'apollo-angular';
import { map } from 'rxjs';
import { type GroupMatchListFieldsFragment, NearestMatchesDocument } from './matches.generated';
import { ApiError } from '../../shared/api-error/api-error';
import { MatchGoals } from './match-goals';
import { MatchInfo } from './match-info';
import { MatchResult } from './match-result';
import { MatchSelector } from './match-selector';
import { MatchSignups } from './match-signups';
import { MatchTeams } from './match-teams';

/**
 * The nearest match of all the signed-in user's groups, to sign up for right away; before it the earlier ones they
 * signed up for that are called off. Nothing at all without any. Running a match is done on its group's page.
 */
@Component({
  selector: 'app-nearest-match',
  imports: [
    TranslocoDirective,
    RouterLink,
    ApiError,
    MatchGoals,
    MatchInfo,
    MatchResult,
    MatchSelector,
    MatchSignups,
    MatchTeams,
  ],
  host: { class: 'block' },
  template: `
    <ng-container *transloco="let t; prefix: 'matches'">
      @if (matches.error() || (matches.hasValue() && matches.value().length)) {
        <section
          aria-labelledby="nearest-match-title"
          class="glass-panel mb-6 flex flex-col gap-4 p-6"
        >
          <h2 id="nearest-match-title" class="text-2xl font-semibold">{{ t('nearest') }}</h2>
          @if (matches.error()) {
            <app-api-error [error]="matches.error()" />
          } @else {
            @for (item of matches.value(); track item.match.id) {
              <article
                class="flex flex-col gap-2 not-first-of-type:border-t not-first-of-type:border-white/15 not-first-of-type:pt-4"
              >
                <a
                  [routerLink]="['/groups', item.groupId, 'matches']"
                  class="self-start text-sm wrap-anywhere text-primary underline-offset-4 hover:underline"
                  >{{ t('ofGroup', { group: item.groupName }) }}</a
                >
                <app-match-info [match]="item.match" />
                @if (!item.match.cancelledAt) {
                  @if (item.match.score) {
                    <app-match-result [match]="item.match" />
                  }
                  @if (item.match.goals.length) {
                    <app-match-goals [match]="item.match" />
                  }
                  @if (item.match.selector) {
                    <app-match-selector [match]="item.match" />
                  }
                  @if (item.match.lineupsPublished) {
                    <app-match-teams
                      [match]="item.match"
                      [formerPlayer]="t('signups.formerPlayer')"
                    />
                  }
                  <app-match-signups
                    [match]="item.match"
                    [member]="true"
                    (changed)="show($event)"
                  />
                }
              </article>
            }
          }
        </section>
      }
    </ng-container>
  `,
})
export class NearestMatch {
  private readonly apollo = inject(Apollo);

  protected readonly matches = rxResource({
    stream: () =>
      this.apollo
        .query({ query: NearestMatchesDocument, fetchPolicy: 'network-only' })
        .pipe(map(({ data }) => data?.nearestMatches ?? [])),
  });

  /** After signing up or withdrawing: the same matches as they are now. */
  protected show({ upcoming }: GroupMatchListFieldsFragment): void {
    this.matches.update((items) =>
      items?.map((item) => ({
        ...item,
        match: upcoming.find((match) => match.id === item.match.id) ?? item.match,
      })),
    );
  }
}
