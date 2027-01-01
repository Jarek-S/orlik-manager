/** As in the API. */
export type TeamSide = 'HOME' | 'AWAY';

export interface Team {
  readonly side: TeamSide;
  /** Null: the default name. */
  readonly name: string | null;
}

/** Somebody on the list of a match (not on the waiting list). */
export interface TeamPlayer {
  readonly id: string;
  readonly name: string;
  /** Null: in no team, or the teams are not published. */
  readonly team: TeamSide | null;
}

/** A team as the page shows it: the name given to it or the default one, and who plays in it. */
export interface TeamLineup<P extends TeamPlayer> extends Team {
  /** 1 or 2 — for the default name. */
  readonly number: number;
  readonly members: readonly P[];
}

/** Both teams, the first one first, with their members in the order of the list. */
export function teamLineups<P extends TeamPlayer>(
  teams: readonly Team[],
  players: readonly P[],
): readonly TeamLineup<P>[] {
  return teams.map((team, index) => ({
    side: team.side,
    number: index + 1,
    name: team.name,
    members: players.filter((player) => player.team === team.side),
  }));
}

/**
 * The teams are picked: everybody on the list is in a team and the teams are even (one more in one of them when
 * the number is odd).
 */
export function teamsComplete(players: readonly TeamPlayer[]): boolean {
  const home = players.filter((player) => player.team === 'HOME').length;
  const away = players.filter((player) => player.team === 'AWAY').length;
  return players.length > 0 && home + away === players.length && Math.abs(home - away) <= 1;
}
