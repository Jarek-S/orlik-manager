import {
  Component,
  computed,
  inject,
  input,
  output,
  signal,
  type TemplateRef,
} from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map, type Observable } from 'rxjs';
import {
  AssignQuickListTeamDocument,
  ClearQuickListTeamsDocument,
  DrawQuickListTeamsDocument,
  PublishQuickListLineupsDocument,
  type QuickListFieldsFragment,
  RenameQuickListTeamDocument,
  type TeamSide,
} from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';
import { Lineups } from './lineups';
import { AllowedText, cleanText } from '../../shared/user-text/user-text';
import { PersonName } from './person-name';
import { PlacesControl } from './places-control';
import { type Signup, teamLineups } from './teams';

/**
 * The organizer's list once the sign-ups are closed or the match has started — from then on at any time, also after
 * the match: the people on the list (not the waiting list) with a button per team, a tap puts the person into it,
 * a tap on the pressed one takes them out. A switch shows the teams in two columns instead, as players see them.
 * Names of the teams, a random split, clearing (after a confirmation), and publishing for the players.
 * Each change gives the whole list back through `changed`.
 */
@Component({
  selector: 'app-teams-editor',
  imports: [
    TranslocoDirective,
    NgTemplateOutlet,
    HlmButton,
    ApiError,
    Lineups,
    PersonName,
    PlacesControl,
    AllowedText,
  ],
  templateUrl: './teams-editor.html',
})
export class TeamsEditor {
  private readonly apollo = inject(Apollo);

  readonly list = input.required<QuickListFieldsFragment>();
  /** Buttons next to each person (removing an entry), from the page. */
  readonly actions = input<TemplateRef<{ $implicit: Signup }> | null>(null);
  readonly changed = output<QuickListFieldsFragment>();

  /** The list with the team buttons, or the teams in two columns. */
  protected readonly view = signal<'list' | 'teams'>('list');
  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);
  /** "Clear" asks once more: it undoes the whole split. */
  protected readonly confirmingClear = signal(false);

  protected readonly teams = computed(() => teamLineups(this.list().match));
  protected readonly players = computed(() =>
    this.list().match.signups.filter((signup) => signup.status === 'CONFIRMED'),
  );
  /**
   * The teams are picked: everybody on the list is in a team and the teams are even (one more in one of them when
   * the number is odd). Only then can they be published.
   */
  protected readonly complete = computed(() => {
    const players = this.players();
    const home = players.filter((player) => player.team === 'HOME').length;
    const away = players.filter((player) => player.team === 'AWAY').length;
    return players.length > 0 && home + away === players.length && Math.abs(home - away) <= 1;
  });
  /** A tap on the team the person is in takes them out of it. */
  protected assign(signup: Signup, side: TeamSide): void {
    this.run(
      this.apollo
        .mutate({
          mutation: AssignQuickListTeamDocument,
          fetchPolicy: 'no-cache',
          variables: {
            token: this.list().token,
            signupId: signup.id,
            side: signup.team === side ? null : side,
          },
        })
        .pipe(map((result) => result.data?.assignQuickListTeam)),
    );
  }

  /** A name without a letter ("...") is no name: the team gets its default one back. */
  protected rename(side: TeamSide, current: string | null, typed: string): void {
    const cleaned = cleanText(typed);
    const name = /\p{L}/u.test(cleaned) ? cleaned : '';
    if (name === (current ?? '')) {
      return;
    }
    this.run(
      this.apollo
        .mutate({
          mutation: RenameQuickListTeamDocument,
          fetchPolicy: 'no-cache',
          variables: { token: this.list().token, side, name: name || null },
        })
        .pipe(map((result) => result.data?.renameQuickListTeam)),
    );
  }

  protected draw(): void {
    this.run(
      this.apollo
        .mutate({
          mutation: DrawQuickListTeamsDocument,
          fetchPolicy: 'no-cache',
          variables: { token: this.list().token },
        })
        .pipe(map((result) => result.data?.drawQuickListTeams)),
    );
  }

  protected clear(): void {
    this.run(
      this.apollo
        .mutate({
          mutation: ClearQuickListTeamsDocument,
          fetchPolicy: 'no-cache',
          variables: { token: this.list().token },
        })
        .pipe(map((result) => result.data?.clearQuickListTeams)),
      () => this.confirmingClear.set(false),
    );
  }

  protected publish(published: boolean): void {
    this.run(
      this.apollo
        .mutate({
          mutation: PublishQuickListLineupsDocument,
          fetchPolicy: 'no-cache',
          variables: { token: this.list().token, published },
        })
        .pipe(map((result) => result.data?.publishQuickListLineups)),
    );
  }

  private run(operation: Observable<QuickListFieldsFragment | undefined>, done?: () => void): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    operation.subscribe({
      next: (list) => {
        this.busy.set(false);
        if (list) {
          this.changed.emit(list);
        }
        done?.();
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.error.set(error);
      },
    });
  }
}
