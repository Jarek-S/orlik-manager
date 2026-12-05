import { Component, computed, inject, input, output, signal } from '@angular/core';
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
import { type Signup, teamLineups } from './teams';

/**
 * The organizer splits the people on the list (not the waiting list) into two teams: a tap on a team's button puts
 * the person into it, a tap on the pressed one takes them out. Names of the teams, a random split, clearing (after
 * a confirmation), and publishing for the players. Only once the sign-ups are closed or the match has started
 * (`editable`) — before that just a note; from then on at any time, also after the match.
 * Each change gives the whole list back through `changed`.
 */
@Component({
  selector: 'app-teams-editor',
  imports: [TranslocoDirective, HlmButton, ApiError],
  templateUrl: './teams-editor.html',
})
export class TeamsEditor {
  private readonly apollo = inject(Apollo);

  readonly list = input.required<QuickListFieldsFragment>();
  /** The sign-ups are closed or the match has started: the teams can be picked. */
  readonly editable = input(false);
  readonly changed = output<QuickListFieldsFragment>();

  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);
  /** "Clear" asks once more: it undoes the whole split. */
  protected readonly confirmingClear = signal(false);

  protected readonly teams = computed(() => teamLineups(this.list().match));
  protected readonly players = computed(() =>
    this.list().match.signups.filter((signup) => signup.status === 'CONFIRMED'),
  );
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

  protected rename(side: TeamSide, current: string | null, name: string): void {
    if (name.trim() === (current ?? '')) {
      return;
    }
    this.run(
      this.apollo
        .mutate({
          mutation: RenameQuickListTeamDocument,
          fetchPolicy: 'no-cache',
          variables: { token: this.list().token, side, name: name.trim() || null },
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
