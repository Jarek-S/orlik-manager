import { Component, inject, input } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { TranslocoDirective, TranslocoService } from '@jsverse/transloco';
import { type GroupMatchFieldsFragment } from './matches.generated';
import { formatMatchDate } from '../../shared/match-time/match-date';

/** When, where and how a match ahead is played, or that it is called off and why. */
@Component({
  selector: 'app-match-info',
  imports: [TranslocoDirective],
  host: { class: 'block min-w-0 wrap-anywhere' },
  template: `
    <ng-container *transloco="let t; prefix: 'matches'">
      @if (match().cancelledAt) {
        <p class="font-medium text-destructive">{{ t('cancelled') }}</p>
        @if (match().cancellationReason) {
          <p class="text-sm whitespace-pre-line">{{ match().cancellationReason }}</p>
        }
      }
      <p class="font-medium" [class.line-through]="match().cancelledAt">
        {{ date(match().startsAt) }}
      </p>
      <p>
        {{ match().venue }}
        @if (match().address) {
          <span class="text-sm text-muted-foreground">· {{ match().address }}</span>
        }
      </p>
      <p class="text-sm text-muted-foreground">
        {{ t('teams', { count: match().playersPerTeam }) }}
        @if (!match().withGoalkeeper) {
          · {{ t('noGoalkeeper') }}
        }
      </p>
      @if (match().signupsEndHoursBefore && !match().cancelledAt) {
        <p class="text-sm text-muted-foreground">
          {{ t('deadline', { date: date(match().signupDeadline) }) }}
        </p>
      }
      @if (match().note) {
        <p class="mt-1 text-sm whitespace-pre-line">{{ match().note }}</p>
      }
    </ng-container>
  `,
})
export class MatchInfo {
  private readonly lang = toSignal(inject(TranslocoService).langChanges$, { initialValue: 'pl' });

  readonly match = input.required<GroupMatchFieldsFragment>();

  protected date(time: string): string {
    return formatMatchDate(time, this.lang());
  }
}
