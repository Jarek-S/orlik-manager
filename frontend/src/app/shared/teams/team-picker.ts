import { Component, computed, input, output, signal, type TemplateRef } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { ApiError } from '../api-error/api-error';
import { AllowedText, cleanText } from '../user-text/user-text';
import { Lineups } from './lineups';
import { PersonName } from './person-name';
import { type Team, teamLineups, type TeamPlayer, teamsComplete, type TeamSide } from './teams';

let pickers = 0;

/**
 * Picking the teams of a match: the people on the list (not the waiting list) with a button per team, a tap puts the
 * person into it, a tap on the pressed one takes them out. A switch shows the teams in two columns instead, as
 * players see them. Names of the teams, a random split, clearing (after a confirmation), and publishing for the
 * players. It only asks for the changes; the parent makes them and gives the new teams and players back. What the
 * parent puts inside comes next to the switch.
 */
@Component({
  selector: 'app-team-picker',
  imports: [
    TranslocoDirective,
    NgTemplateOutlet,
    HlmButton,
    ApiError,
    Lineups,
    PersonName,
    AllowedText,
  ],
  templateUrl: './team-picker.html',
})
export class TeamPicker<P extends TeamPlayer> {
  readonly teams = input.required<readonly Team[]>();
  /** Everybody on the list, in its order. */
  readonly players = input.required<readonly P[]>();
  readonly published = input.required<boolean>();
  /** A change is being made. */
  readonly busy = input(false);
  /** Why the last change failed. */
  readonly error = input<unknown>(null);
  /** Buttons next to each person, from the page. */
  readonly actions = input<TemplateRef<{ $implicit: P }> | null>(null);

  /** No side: out of the teams. */
  readonly assigned = output<{ player: P; side: TeamSide | null }>();
  /** No name: the default one. */
  readonly renamed = output<{ side: TeamSide; name: string | null }>();
  readonly drawn = output();
  readonly cleared = output();
  readonly publishing = output<boolean>();

  /** For ids: a page may show several matches. */
  protected readonly uid = `teams-${++pickers}`;
  /** The list with the team buttons, or the teams in two columns. */
  protected readonly view = signal<'list' | 'teams'>('list');
  /** "Clear" asks once more: it undoes the whole split. */
  protected readonly confirmingClear = signal(false);
  protected readonly lineups = computed(() => teamLineups(this.teams(), this.players()));
  /** Only then can the teams be published. */
  protected readonly complete = computed(() => teamsComplete(this.players()));

  /** A tap on the team the person is in takes them out of it. */
  protected assign(player: P, side: TeamSide): void {
    this.assigned.emit({ player, side: player.team === side ? null : side });
  }

  protected clear(): void {
    this.confirmingClear.set(false);
    this.cleared.emit();
  }

  /** A name without a letter ("...") is no name: the team gets its default one back. */
  protected rename(side: TeamSide, current: string | null, typed: string): void {
    const cleaned = cleanText(typed);
    const name = /\p{L}/u.test(cleaned) ? cleaned : '';
    if (name !== (current ?? '')) {
      this.renamed.emit({ side, name: name || null });
    }
  }
}
