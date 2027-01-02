import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { ApolloTestingController, ApolloTestingModule } from 'apollo-angular/testing';
import pl from '../../../../public/i18n/pl.json';
import {
  type GroupMatchFieldsFragment,
  NearestMatchesDocument,
  SignUpForGroupMatchDocument,
} from './matches.generated';
import { NearestMatch } from './nearest-match';

describe('NearestMatch', () => {
  let apollo: ApolloTestingController;
  const match: GroupMatchFieldsFragment & { __typename: 'GroupMatch' } = {
    __typename: 'GroupMatch',
    id: 'm1',
    date: '2099-07-05',
    time: '20:00:00',
    startsAt: '2099-07-05T20:00:00+02:00',
    pitchId: null,
    venue: 'Orlik Północ',
    address: null,
    playersPerTeam: 7,
    withGoalkeeper: true,
    signupLimit: 16,
    signupDeadline: '2099-07-05T20:00:00+02:00',
    signupsEndHoursBefore: 0,
    note: null,
    cancelledAt: null,
    cancellationReason: null,
    selector: null,
    lineupsPublished: false,
    teams: [],
    score: null,
    goals: [],
    signups: [],
  };
  const cancelled = {
    ...match,
    id: 'm0',
    startsAt: '2099-07-01T20:00:00+02:00',
    cancelledAt: '2099-06-30T20:00:00+02:00',
    cancellationReason: 'Boisko zalane',
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [
        ApolloTestingModule,
        TranslocoTestingModule.forRoot({
          langs: { pl },
          translocoConfig: { availableLangs: ['pl'], defaultLang: 'pl' },
        }),
      ],
      providers: [provideRouter([])],
    });
    apollo = TestBed.inject(ApolloTestingController);
  });

  afterEach(() => apollo.verify());

  async function open(...matches: GroupMatchFieldsFragment[]) {
    const fixture = TestBed.createComponent(NearestMatch);
    fixture.detectChanges();
    const settle = async () => {
      await fixture.whenStable();
      fixture.detectChanges();
    };
    apollo.expectOne(NearestMatchesDocument).flushData({
      nearestMatches: matches.map((item) => ({
        __typename: 'NearestMatch',
        groupId: 'g1',
        groupName: 'Czwartkowa',
        match: item,
      })),
    });
    await settle();
    return { page: fixture.nativeElement as HTMLElement, settle };
  }

  it('shows nothing without a match', async () => {
    const { page } = await open();
    expect(page.textContent?.trim()).toBe('');
  });

  it('lets the user sign up at once and leads to the group', async () => {
    const { page, settle } = await open(match);
    expect(page.querySelector('a')?.getAttribute('href')).toBe('/groups/g1/matches');
    expect(page.querySelector('a')?.textContent).toContain('Czwartkowa');
    const buttons = page.querySelectorAll('button');
    expect([...buttons].map((button) => button.textContent?.trim())).toEqual(['Zapisz się']);

    buttons[0].click();
    const operation = apollo.expectOne(SignUpForGroupMatchDocument);
    expect(operation.operation.variables).toEqual({ matchId: 'm1' });
    const mine = {
      __typename: 'GroupMatchSignup' as const,
      playerId: 'p1',
      name: 'Ania',
      status: 'CONFIRMED' as const,
      waitlistPosition: null,
      team: null,
      me: true,
    };
    operation.flushData({
      signUpForGroupMatch: {
        __typename: 'GroupMatchList',
        upcoming: [
          { ...match, signups: [mine] },
          { ...match, id: 'm2' },
        ],
        past: [],
      },
    });
    await settle();
    expect(page.querySelector('[data-testid="my-signup"]')?.textContent).toContain('na liście');
    expect(page.querySelectorAll('article')).toHaveLength(1);
  });

  it('says first that an earlier match is called off', async () => {
    const { page } = await open(cancelled, match);
    const [first, second] = page.querySelectorAll('article');
    expect(first.textContent).toContain('Mecz odwołany');
    expect(first.textContent).toContain('Boisko zalane');
    expect(first.querySelector('button')).toBeNull();
    expect(second.querySelector('button')).not.toBeNull();
  });
});
