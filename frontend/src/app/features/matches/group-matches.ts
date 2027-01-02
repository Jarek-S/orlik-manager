import { Component, computed, inject, input, linkedSignal } from '@angular/core';
import { rxResource, toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { TranslocoDirective, TranslocoService } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideArrowLeft, lucidePencil } from '@ng-icons/lucide';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map } from 'rxjs';
import {
  type GroupMatchFieldsFragment,
  type GroupMatchListFieldsFragment,
  GroupMatchesDocument,
} from './matches.generated';
import { ApiError } from '../../shared/api-error/api-error';
import { formatMatchDate } from '../../shared/match-time/match-date';
import { MatchForm } from './match-form';
import { MatchGoals } from './match-goals';
import { MatchInfo } from './match-info';
import { MatchResult } from './match-result';
import { MatchSelector } from './match-selector';
import { MatchSignups } from './match-signups';
import { MatchTeams } from './match-teams';

/** A group's matches (`/groups/<id>/matches`): its members see them and sign up, the owner and admins plan them. */
@Component({
  selector: 'app-group-matches',
  imports: [
    TranslocoDirective,
    RouterLink,
    HlmButton,
    NgIcon,
    ApiError,
    MatchForm,
    MatchGoals,
    MatchInfo,
    MatchResult,
    MatchSelector,
    MatchSignups,
    MatchTeams,
  ],
  providers: [provideIcons({ lucideArrowLeft, lucidePencil })],
  host: { class: 'flex min-h-0 flex-col' },
  template: `
    <div *transloco="let t; prefix: 'matches'" class="panel-page items-center">
      @if (page.isLoading()) {
        <p class="text-muted-foreground">{{ t('loading') }}</p>
      } @else if (page.error()) {
        <section class="glass-panel flex w-full max-w-md flex-col gap-4 p-6">
          <p class="font-medium">{{ t('error') }}</p>
          <app-api-error [error]="page.error()" />
          <a hlmBtn routerLink="/" class="self-start">{{ t('home') }}</a>
        </section>
      } @else if (page.value(); as data) {
        <section
          aria-labelledby="matches-title"
          class="glass-panel flex min-h-0 w-full max-w-xl flex-col gap-4 p-6"
        >
          <header class="flex shrink-0 flex-col gap-1">
            <a
              [routerLink]="['/groups', id()]"
              class="mb-2 flex items-center gap-1.5 self-start text-sm wrap-anywhere text-muted-foreground hover:text-foreground hover:underline"
            >
              <ng-icon name="lucideArrowLeft" aria-hidden="true" class="shrink-0" />
              {{ data.group.name }}
            </a>
            <div class="flex min-h-8 items-center justify-between gap-3">
              <h1 id="matches-title" class="text-2xl font-semibold">{{ t('title') }}</h1>
              @if (manages() && open() !== 'new') {
                <button hlmBtn size="sm" type="button" (click)="open.set('new')">
                  {{ t('add') }}
                </button>
              }
            </div>
          </header>
          <div class="panel-list">
            @if (manages() && open() === 'new') {
              <app-match-form
                class="mb-3"
                [groupId]="id()"
                (changed)="show($event)"
                (closed)="open.set(null)"
              />
            }
            @if (!data.matches.upcoming.length && open() !== 'new') {
              <p class="text-muted-foreground">{{ t(manages() ? 'emptyManager' : 'empty') }}</p>
            }
            <ul class="flex flex-col" data-testid="upcoming">
              @for (match of data.matches.upcoming; track match.id) {
                <li class="border-t border-white/15 py-3">
                  @if (mayEdit(match) && open() === match.id) {
                    <app-match-form
                      [groupId]="id()"
                      [match]="match"
                      (changed)="show($event)"
                      (closed)="open.set(null)"
                    />
                  } @else {
                    <div class="flex items-start gap-3">
                      <app-match-info class="flex-1" [match]="match" />
                      @if (mayEdit(match)) {
                        <button
                          hlmBtn
                          variant="ghost"
                          size="icon-sm"
                          type="button"
                          class="shrink-0"
                          [attr.aria-label]="t('editName', { date: date(match.startsAt) })"
                          (click)="open.set(match.id)"
                        >
                          <ng-icon name="lucidePencil" aria-hidden="true" />
                        </button>
                      }
                    </div>
                    @if (!match.cancelledAt) {
                      @if (match.score || entersResult(match)) {
                        <app-match-result
                          class="mt-2"
                          [match]="match"
                          [enters]="entersResult(match)"
                          (changed)="show($event)"
                        />
                      }
                      @if (match.goals.length || entersResult(match)) {
                        <app-match-goals
                          class="mt-2"
                          [match]="match"
                          [enters]="entersResult(match)"
                          (changed)="show($event)"
                        />
                      }
                      <app-match-selector
                        class="mt-2"
                        [match]="match"
                        [players]="data.group.players"
                        [manages]="manages()"
                        (changed)="show($event)"
                      />
                      <app-match-teams
                        class="mt-2"
                        [match]="match"
                        [formerPlayer]="t('signups.formerPlayer')"
                        [picks]="picksTeams(match)"
                        (changed)="show($event)"
                      />
                      <app-match-signups
                        class="mt-2"
                        [match]="match"
                        [players]="data.group.players"
                        [member]="!!data.group.myRole && !data.group.closedAt"
                        [manages]="manages()"
                        [expanded]="match.id === nearest() && !match.lineupsPublished"
                        (changed)="show($event)"
                      />
                    } @else if (match.signups.length) {
                      <p class="mt-1 text-sm text-muted-foreground wrap-anywhere">
                        {{ t('cancelledSignups') }}
                        @for (signup of match.signups; track signup.playerId) {
                          {{ signup.name ?? t('signups.formerPlayer') }}{{ $last ? '' : ', ' }}
                        }
                      </p>
                    }
                  }
                </li>
              }
            </ul>
            @if (data.matches.past.length) {
              <details class="border-t border-white/15 py-2" data-testid="past">
                <summary
                  class="min-h-8 cursor-pointer content-center text-sm text-muted-foreground"
                >
                  {{ t('past') }}
                </summary>
                <ul class="flex flex-col">
                  @for (match of data.matches.past; track match.id) {
                    <li class="border-t border-white/15 py-2 wrap-anywhere">
                      <p>
                        {{ date(match.startsAt) }}
                        @if (match.cancelledAt) {
                          <span class="text-sm text-destructive">· {{ t('cancelled') }}</span>
                        }
                      </p>
                      <p class="text-sm text-muted-foreground">{{ match.venue }}</p>
                      @if (match.score || entersResult(match)) {
                        <app-match-result
                          class="my-1"
                          [match]="match"
                          [enters]="entersResult(match)"
                          (changed)="show($event)"
                        />
                      }
                      @if (match.goals.length || entersResult(match)) {
                        <app-match-goals
                          class="my-1"
                          [match]="match"
                          [enters]="entersResult(match)"
                          (changed)="show($event)"
                        />
                      }
                      @if (manages() && correcting() === match.id) {
                        <app-match-signups
                          class="mt-1"
                          [match]="match"
                          [players]="data.group.players"
                          [manages]="true"
                          [expanded]="true"
                          (changed)="show($event)"
                        />
                        <app-match-teams
                          class="my-2"
                          [match]="match"
                          [formerPlayer]="t('signups.formerPlayer')"
                          [picks]="true"
                          (changed)="show($event)"
                        />
                      } @else if (match.lineupsPublished && !match.cancelledAt) {
                        <app-match-teams
                          class="mt-1"
                          [match]="match"
                          [formerPlayer]="t('signups.formerPlayer')"
                        />
                      } @else if (played(match).length) {
                        <p class="text-sm">
                          @for (signup of played(match); track signup.playerId) {
                            {{ signup.name ?? t('signups.formerPlayer') }}{{ $last ? '' : ', ' }}
                          }
                        </p>
                      }
                      @if (manages() && !match.cancelledAt) {
                        <button
                          hlmBtn
                          [variant]="correcting() === match.id ? 'ghost' : 'outline'"
                          size="sm"
                          type="button"
                          class="mt-1"
                          (click)="correcting.set(correcting() === match.id ? null : match.id)"
                        >
                          {{ t(correcting() === match.id ? 'corrected' : 'correct') }}
                        </button>
                      }
                    </li>
                  }
                </ul>
              </details>
            }
          </div>
        </section>
      }
    </div>
  `,
})
export class GroupMatches {
  private readonly apollo = inject(Apollo);
  private readonly lang = toSignal(inject(TranslocoService).langChanges$, { initialValue: 'pl' });

  /** Route parameter: the group. */
  readonly id = input.required<string>();

  protected readonly page = rxResource({
    params: () => this.id(),
    stream: ({ params: groupId }) =>
      this.apollo
        .query({
          query: GroupMatchesDocument,
          variables: { groupId },
          fetchPolicy: 'network-only',
        })
        .pipe(map(({ data }) => (data ? { group: data.group, matches: data.groupMatches } : null))),
  });
  /** The signed-in user runs the group and it is open; the backend decides, this only hides what would fail. */
  protected readonly manages = computed(() => {
    const group = this.page.hasValue() ? this.page.value()?.group : null;
    return !group?.closedAt && (group?.myRole === 'OWNER' || group?.myRole === 'ADMIN');
  });
  /** Whose form is open: a match's id or `new`. */
  protected readonly open = linkedSignal<string, string | null>({
    source: this.id,
    computation: () => null,
  });

  /** The past match whose list and teams are being corrected. */
  protected readonly correcting = linkedSignal<string, string | null>({
    source: this.id,
    computation: () => null,
  });

  /** The first match that will take place: the one people look for. */
  protected readonly nearest = computed(() =>
    this.page.hasValue()
      ? this.page.value()?.matches.upcoming.find((match) => !match.cancelledAt)?.id
      : undefined,
  );

  /** Until the kick-off, unless called off. */
  protected mayEdit(match: GroupMatchFieldsFragment): boolean {
    return this.manages() && !match.cancelledAt && new Date(match.startsAt).getTime() > Date.now();
  }

  /** The selector does, and whoever runs the group; in an open one. */
  protected picksTeams(match: GroupMatchFieldsFragment): boolean {
    const group = this.page.hasValue() ? this.page.value()?.group : null;
    return this.manages() || (!group?.closedAt && !!match.selector?.me);
  }

  /** The same people as the teams, once the match has started. */
  protected entersResult(match: GroupMatchFieldsFragment): boolean {
    return (
      this.picksTeams(match) &&
      !match.cancelledAt &&
      new Date(match.startsAt).getTime() <= Date.now()
    );
  }

  /** Those on the list, not the ones who only waited; nobody in a match called off. */
  protected played(match: GroupMatchFieldsFragment) {
    return match.cancelledAt ? [] : match.signups.filter((signup) => signup.status === 'CONFIRMED');
  }

  protected date(time: string): string {
    return formatMatchDate(time, this.lang());
  }

  protected show(matches: GroupMatchListFieldsFragment): void {
    this.page.update((page) => page && { ...page, matches });
  }
}
