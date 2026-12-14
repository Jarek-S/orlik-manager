import type { QuickListFieldsFragment } from '../../core/graphql/generated';

type Signup = QuickListFieldsFragment['match']['signups'][number];

/** A quick list as the API returns it, for tests and stories. */
export function quickList(
  overrides: Partial<Omit<QuickListFieldsFragment, 'match'>> & {
    match?: Partial<QuickListFieldsFragment['match']>;
  } = {},
): QuickListFieldsFragment {
  const { match, ...list } = overrides;
  return {
    __typename: 'QuickList',
    token: 'k7Qx2vLp9aBc',
    repeatsWeekly: true,
    organizer: false,
    selector: false,
    ...list,
    match: {
      __typename: 'QuickListMatch',
      id: '0193a0b4-7c3e-7d2a-9f1e-3b5c6d7e8f90',
      date: '2099-12-01',
      time: '20:00:00',
      startsAt: '2099-12-01T20:00:00+01:00',
      venue: 'Orlik Słoneczna',
      signupLimit: 2,
      note: null,
      signupsClosed: false,
      played: false,
      lineupsPublished: false,
      teams: teams(),
      signups: [],
      ...match,
    },
  } as QuickListFieldsFragment;
}

let nextId = 1;

export function signup(overrides: Partial<Signup> = {}): Signup {
  return {
    __typename: 'QuickListSignup',
    id: `0193a0b4-7c3e-7d2a-9f1e-${String(nextId++).padStart(12, '0')}`,
    name: 'Anna',
    status: 'CONFIRMED',
    waitlistPosition: null,
    mine: false,
    team: null,
    selector: false,
    ...overrides,
  } as Signup;
}

/** Both teams of a match with the organizer's names ({@code null}: the default name). */
export function teams(
  home: string | null = null,
  away: string | null = null,
): QuickListFieldsFragment['match']['teams'] {
  return [
    { side: 'HOME', name: home },
    { side: 'AWAY', name: away },
  ];
}
