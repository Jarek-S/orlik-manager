import type { QuickListFieldsFragment, TeamSide } from '../../core/graphql/generated';

type Match = QuickListFieldsFragment['match'];
export type Signup = Match['signups'][number];

/** A team as the page shows it: the organizer's name or the default one, and who plays in it. */
export interface TeamLineup {
  readonly side: TeamSide;
  /** 1 or 2 — for the default name. */
  readonly number: number;
  readonly name: string | null;
  readonly members: readonly Signup[];
}

/** Both teams, the first one first, with their members in sign-up order. */
export function teamLineups(match: Match): readonly TeamLineup[] {
  return match.teams.map((team, index) => ({
    side: team.side,
    number: index + 1,
    name: team.name,
    members: match.signups.filter((signup) => signup.team === team.side),
  }));
}
