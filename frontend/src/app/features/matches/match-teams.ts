import { Component, computed, inject, input, output, signal } from '@angular/core';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map, type Observable } from 'rxjs';
import {
  AssignToGroupMatchTeamDocument,
  ClearGroupMatchTeamsDocument,
  DrawGroupMatchTeamsDocument,
  type GroupMatchFieldsFragment,
  type GroupMatchListFieldsFragment,
  PublishGroupMatchLineupsDocument,
  RenameGroupMatchTeamDocument,
} from './matches.generated';
import { Lineups } from '../../shared/teams/lineups';
import { TeamPicker } from '../../shared/teams/team-picker';
import { type TeamSide } from '../../shared/teams/teams';

/**
 * The teams of a match: everybody in the group sees them once published; the selector and whoever runs the group
 * ({@link picks}) pick them. Every change gives the group's matches back through {@link changed}.
 */
@Component({
  selector: 'app-match-teams',
  imports: [TranslocoDirective, HlmButton, Lineups, TeamPicker],
  host: { class: 'block' },
  template: `
    <div *transloco="let t; prefix: 'matches.lineups'" class="flex flex-col gap-2">
      @if (picks() && picking()) {
        <app-team-picker
          [teams]="match().teams"
          [players]="players()"
          [published]="match().lineupsPublished"
          [busy]="busy()"
          [error]="error()"
          (assigned)="assign($event.player.id, $event.side)"
          (renamed)="rename($event.side, $event.name)"
          (drawn)="draw()"
          (cleared)="clear()"
          (publishing)="publish($event)"
        />
        <button
          hlmBtn
          variant="ghost"
          size="sm"
          type="button"
          class="self-start"
          (click)="picking.set(false)"
        >
          {{ t('done') }}
        </button>
      } @else {
        @if (match().lineupsPublished) {
          <app-lineups [teams]="match().teams" [players]="players()" [titled]="false" />
        }
        @if (picks() && players().length) {
          <div class="flex flex-wrap items-center gap-x-3 gap-y-1">
            <button hlmBtn variant="outline" size="sm" type="button" (click)="picking.set(true)">
              {{ t(started() ? 'change' : 'pick') }}
            </button>
            @if (started() && !match().lineupsPublished) {
              <p class="text-sm text-muted-foreground">{{ t('draft') }}</p>
            }
          </div>
        }
      }
    </div>
  `,
})
export class MatchTeams {
  private readonly apollo = inject(Apollo);

  readonly match = input.required<GroupMatchFieldsFragment>();
  /** Shown instead of a name removed for good. */
  readonly formerPlayer = input.required<string>();
  /** The signed-in user may pick the teams. */
  readonly picks = input(false);
  readonly changed = output<GroupMatchListFieldsFragment>();

  protected readonly picking = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);
  protected readonly players = computed(() =>
    this.match()
      .signups.filter((signup) => signup.status === 'CONFIRMED')
      .map((signup) => ({
        id: signup.playerId,
        name: signup.name ?? this.formerPlayer(),
        team: signup.team,
      })),
  );
  /** Somebody is in a team already. */
  protected readonly started = computed(() => this.players().some((player) => player.team));

  protected assign(playerId: string, side: TeamSide | null): void {
    this.run(
      this.apollo
        .mutate({
          mutation: AssignToGroupMatchTeamDocument,
          fetchPolicy: 'no-cache',
          variables: { matchId: this.match().id, playerId, side },
        })
        .pipe(map((result) => result.data?.assignToGroupMatchTeam)),
    );
  }

  protected rename(side: TeamSide, name: string | null): void {
    this.run(
      this.apollo
        .mutate({
          mutation: RenameGroupMatchTeamDocument,
          fetchPolicy: 'no-cache',
          variables: { matchId: this.match().id, side, name },
        })
        .pipe(map((result) => result.data?.renameGroupMatchTeam)),
    );
  }

  protected draw(): void {
    this.run(
      this.apollo
        .mutate({
          mutation: DrawGroupMatchTeamsDocument,
          fetchPolicy: 'no-cache',
          variables: { matchId: this.match().id },
        })
        .pipe(map((result) => result.data?.drawGroupMatchTeams)),
    );
  }

  protected clear(): void {
    this.run(
      this.apollo
        .mutate({
          mutation: ClearGroupMatchTeamsDocument,
          fetchPolicy: 'no-cache',
          variables: { matchId: this.match().id },
        })
        .pipe(map((result) => result.data?.clearGroupMatchTeams)),
    );
  }

  protected publish(published: boolean): void {
    this.run(
      this.apollo
        .mutate({
          mutation: PublishGroupMatchLineupsDocument,
          fetchPolicy: 'no-cache',
          variables: { matchId: this.match().id, published },
        })
        .pipe(map((result) => result.data?.publishGroupMatchLineups)),
    );
  }

  private run(change: Observable<GroupMatchListFieldsFragment | undefined>): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    change.subscribe({
      next: (matches) => {
        this.busy.set(false);
        if (matches) {
          this.changed.emit(matches);
        }
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.error.set(error);
      },
    });
  }
}
