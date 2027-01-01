import {
  Component,
  computed,
  inject,
  input,
  output,
  signal,
  type TemplateRef,
} from '@angular/core';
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
} from './quick-list.generated';
import { TeamPicker } from '../../shared/teams/team-picker';
import { PlacesControl } from './places-control';

type Signup = QuickListFieldsFragment['match']['signups'][number];

/**
 * The organizer's list once the sign-ups are closed or the match has started — from then on at any time, also after
 * the match: picking the teams, with the number of places. Each change gives the whole list back through `changed`.
 */
@Component({
  selector: 'app-teams-editor',
  imports: [TeamPicker, PlacesControl],
  template: `
    <app-team-picker
      [teams]="list().match.teams"
      [players]="players()"
      [published]="list().match.lineupsPublished"
      [busy]="busy()"
      [error]="error()"
      [actions]="actions()"
      (assigned)="assign($event.player, $event.side)"
      (renamed)="rename($event.side, $event.name)"
      (drawn)="draw()"
      (cleared)="clear()"
      (publishing)="publish($event)"
    >
      <app-places-control [list]="list()" (changed)="changed.emit($event)" />
    </app-team-picker>
  `,
})
export class TeamsEditor {
  private readonly apollo = inject(Apollo);

  readonly list = input.required<QuickListFieldsFragment>();
  /** Buttons next to each person (removing an entry), from the page. */
  readonly actions = input<TemplateRef<{ $implicit: Signup }> | null>(null);
  readonly changed = output<QuickListFieldsFragment>();

  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);
  protected readonly players = computed(() =>
    this.list().match.signups.filter((signup) => signup.status === 'CONFIRMED'),
  );

  protected assign(signup: Signup, side: TeamSide | null): void {
    this.run(
      this.apollo
        .mutate({
          mutation: AssignQuickListTeamDocument,
          fetchPolicy: 'no-cache',
          variables: { token: this.list().token, signupId: signup.id, side },
        })
        .pipe(map((result) => result.data?.assignQuickListTeam)),
    );
  }

  protected rename(side: TeamSide, name: string | null): void {
    this.run(
      this.apollo
        .mutate({
          mutation: RenameQuickListTeamDocument,
          fetchPolicy: 'no-cache',
          variables: { token: this.list().token, side, name },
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

  private run(operation: Observable<QuickListFieldsFragment | undefined>): void {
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
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.error.set(error);
      },
    });
  }
}
