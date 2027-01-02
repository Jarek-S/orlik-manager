import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { ApolloTestingController, ApolloTestingModule } from 'apollo-angular/testing';
import pl from '../../../../public/i18n/pl.json';
import {
  AddGroupMatchGoalDocument,
  AddToGroupMatchDocument,
  AssignToGroupMatchTeamDocument,
  CancelGroupMatchDocument,
  ChooseGroupMatchSelectorDocument,
  CreateGroupMatchDocument,
  DeleteGroupMatchDocument,
  GroupMatchesDocument,
  type GroupMatchFieldsFragment,
  type GroupRole,
  MoveInGroupMatchDocument,
  PublishGroupMatchLineupsDocument,
  RemoveFromGroupMatchDocument,
  RemoveGroupMatchGoalDocument,
  SetGroupMatchScoreDocument,
  SignUpForGroupMatchDocument,
  UpdateGroupMatchDocument,
  WithdrawFromGroupMatchDocument,
} from './matches.generated';
import { GroupPitchesDocument } from '../groups/pitches.generated';
import { GroupMatches } from './group-matches';

describe('GroupMatches', () => {
  let apollo: ApolloTestingController;
  const match: GroupMatchFieldsFragment & { __typename: 'GroupMatch' } = {
    __typename: 'GroupMatch',
    id: 'm1',
    date: '2099-07-05',
    time: '20:00:00',
    startsAt: '2099-07-05T20:00:00+02:00',
    pitchId: 'b1',
    venue: 'Orlik Północ',
    address: 'ul. Sportowa 1',
    playersPerTeam: 7,
    withGoalkeeper: false,
    signupLimit: 16,
    signupDeadline: '2099-07-04T20:00:00+02:00',
    signupsEndHoursBefore: 24,
    note: 'Białe koszulki',
    cancelledAt: null,
    cancellationReason: null,
    selector: null,
    lineupsPublished: false,
    teams: [],
    score: null,
    goals: [],
    signups: [],
  };
  const pitch = {
    __typename: 'Pitch' as const,
    id: 'b2',
    name: 'Hala',
    address: null,
    surface: 'INDOOR' as const,
  };

  beforeEach(() => {
    // The time list (Spartan's select) measures its trigger; jsdom has no ResizeObserver
    globalThis.ResizeObserver ??= class {
      observe = () => undefined;
      unobserve = () => undefined;
      disconnect = () => undefined;
    } as unknown as typeof ResizeObserver;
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

  const players = [
    { __typename: 'Player' as const, id: 'p1', displayName: 'Ania', hasAccount: true },
    { __typename: 'Player' as const, id: 'p2', displayName: 'Wojtek', hasAccount: true },
    { __typename: 'Player' as const, id: 'p3', displayName: 'Zenek', hasAccount: false },
  ];

  function signup(playerId: string, name: string | null, waitlistPosition: number | null = null) {
    return {
      __typename: 'GroupMatchSignup' as const,
      playerId,
      name,
      status: waitlistPosition ? ('WAITLIST' as const) : ('CONFIRMED' as const),
      waitlistPosition,
      me: playerId === 'p1',
      team: null,
    };
  }

  function list(upcoming: GroupMatchFieldsFragment[], past: GroupMatchFieldsFragment[] = []) {
    return { __typename: 'GroupMatchList' as const, upcoming, past };
  }

  async function open(myRole: GroupRole, matches = list([match]), closedAt: string | null = null) {
    const fixture = TestBed.createComponent(GroupMatches);
    fixture.componentRef.setInput('id', 'g1');
    fixture.detectChanges();
    const page = fixture.nativeElement as HTMLElement;
    const settle = async () => {
      await fixture.whenStable();
      fixture.detectChanges();
    };
    apollo.expectOne(GroupMatchesDocument).flushData({
      group: { __typename: 'Group', id: 'g1', name: 'Czwartkowa', myRole, closedAt, players },
      groupMatches: matches,
    });
    await settle();
    return { page, settle, detect: () => fixture.detectChanges() };
  }

  async function openForm(name: string, groupPitches = [pitch], matches = list([match])) {
    const { page, settle, detect } = await open('ADMIN', matches);
    click(page, name);
    // Not settled before the pitches come: the form waits for them
    detect();
    apollo.expectOne(GroupPitchesDocument).flushData({ groupPitches });
    await settle();
    return { page, settle };
  }

  function click(page: HTMLElement, name: string) {
    [...page.querySelectorAll('button')]
      .find((button) =>
        (button.getAttribute('aria-label') ?? button.textContent?.trim())?.startsWith(name),
      )!
      .click();
  }

  function buttonNamed(page: HTMLElement, name: string) {
    return [...page.querySelectorAll('button')].find(
      (button) => button.textContent?.trim() === name,
    )!;
  }

  function buttons(page: HTMLElement) {
    return [...page.querySelectorAll('button')].map((button) => button.textContent?.trim());
  }

  function names(page: HTMLElement, group: 'confirmed' | 'waiting') {
    return [...page.querySelectorAll(`[data-testid="${group}"] li`)].map((item) =>
      item.querySelectorAll('span')[1].textContent?.replace(/\s+/g, ' ').trim(),
    );
  }

  function field(page: HTMLElement, control: string) {
    return page.querySelector<HTMLInputElement>(`[formcontrolname="${control}"]`)!;
  }

  function type(page: HTMLElement, control: string, value: string) {
    field(page, control).value = value;
    field(page, control).dispatchEvent(new Event('input'));
    field(page, control).dispatchEvent(new Event('change'));
  }

  /** By the option's text: a number in a select has an internal value. */
  function pick(page: HTMLElement, control: string, text: string) {
    const select = page.querySelector<HTMLSelectElement>(`[formcontrolname="${control}"]`)!;
    select.value = [...select.options].find((option) => option.text.trim() === text)!.value;
    select.dispatchEvent(new Event('change'));
  }

  it('is only a list for a member, the past matches apart', async () => {
    const past = { ...match, id: 'm0', startsAt: '2025-07-05T20:00:00+02:00', venue: 'Stara hala' };
    const { page } = await open('PLAYER', list([match], [past]));

    const text = page.querySelector('[data-testid="upcoming"]')!.textContent!.replace(/\s+/g, ' ');
    expect(text).toContain('5 lipca 2099 20:00');
    expect(text).toContain('Orlik Północ · ul. Sportowa 1');
    expect(text).toContain('7 na 7 · bez bramkarza');
    expect(text).toContain('Zapisani: 0 z 16');
    expect(text).toContain('Zapisy do: sobota, 4 lipca 2099 20:00');
    expect(text).toContain('Białe koszulki');
    expect(text).not.toContain('Stara hala');
    expect(page.querySelector('[data-testid="past"]')?.textContent).toContain('Stara hala');
    expect(buttons(page)).toEqual(['Zapisz się']);
  });

  it('changes nothing in a closed group, nor the plan of a match that has started', async () => {
    const closed = await open('OWNER', list([match]), '2026-12-01T12:00:00+01:00');
    expect(closed.page.querySelector('button')).toBeNull();

    const started = { ...match, startsAt: new Date(Date.now() - 60_000).toISOString() };
    const { page } = await open('OWNER', list([started]));
    // Only who played is corrected
    expect(buttons(page)).toEqual([
      'Dodaj mecz',
      'Wpisz wynik',
      'Wskaż, kto wybierze składy',
      'Zapisz',
    ]);
  });

  it('shows the result to everybody, with the names of the teams', async () => {
    const past = {
      ...match,
      startsAt: '2025-07-05T20:00:00+02:00',
      score: { __typename: 'GroupMatchScore' as const, home: 5, away: 3 },
      teams: [
        { __typename: 'GroupMatchTeam' as const, side: 'HOME' as const, name: 'Biali' },
        { __typename: 'GroupMatchTeam' as const, side: 'AWAY' as const, name: null },
      ],
    };
    const { page } = await open('PLAYER', list([], [past]));

    const score = page.querySelector('[data-testid="past"] [data-testid="score"]');
    expect(score?.textContent?.replace(/\s+/g, ' ').trim()).toBe('Wynik: Biali 5:3 Drużyna 2');
    expect(page.querySelector('button')).toBeNull();
  });

  it('lets the selector type the result in, correct it and take it back', async () => {
    const played = {
      ...match,
      startsAt: '2025-07-05T20:00:00+02:00',
      selector: {
        __typename: 'GroupMatchSelector' as const,
        playerId: 'p1',
        name: 'Ania',
        me: true,
      },
    };
    const { page, settle } = await open('PLAYER', list([], [played]));
    const goals = (team: 'home' | 'away', value: string) => {
      const input = page.querySelector<HTMLInputElement>(`#${team}-m1`)!;
      input.value = value;
      input.dispatchEvent(new Event('input'));
    };
    click(page, 'Wpisz wynik');
    await settle();
    goals('home', '5');
    goals('away', '1.5');
    click(page, 'Zapisz');
    await settle();
    apollo.expectNone(SetGroupMatchScoreDocument);
    expect(page.textContent).toContain('od 0 do 99');

    goals('away', '0');
    click(page, 'Zapisz');
    const saved = apollo.expectOne(SetGroupMatchScoreDocument);
    expect(saved.operation.variables).toEqual({ matchId: 'm1', score: { home: 5, away: 0 } });
    const score = { __typename: 'GroupMatchScore' as const, home: 5, away: 0 };
    saved.flushData({ setGroupMatchScore: list([], [{ ...played, score }]) });
    await settle();
    expect(page.querySelector('[data-testid="score"]')?.textContent).toContain('5:0');

    click(page, 'Zmień wynik');
    await settle();
    expect(page.querySelector<HTMLInputElement>('#away-m1')!.value).toBe('0');
    click(page, 'Usuń wynik');
    const removed = apollo.expectOne(SetGroupMatchScoreDocument);
    expect(removed.operation.variables).toEqual({ matchId: 'm1', score: null });
    removed.flushData({ setGroupMatchScore: list([], [played]) });
    await settle();
    expect(page.querySelector('[data-testid="score"]')).toBeNull();
  });

  describe('goals', () => {
    const person = (playerId: string, name: string | null) => ({
      __typename: 'GroupMatchPerson' as const,
      playerId,
      name,
    });
    const goal = (
      id: string,
      side: 'HOME' | 'AWAY',
      scorer: ReturnType<typeof person>,
      assist: ReturnType<typeof person> | null = null,
      ownGoal = false,
    ) => ({ __typename: 'GroupMatchGoal' as const, id, side, scorer, assist, ownGoal });
    const ania = person('p1', 'Ania');
    const wojtek = person('p2', 'Wojtek');
    const played = {
      ...match,
      startsAt: '2025-07-05T20:00:00+02:00',
      signups: [
        { ...signup('p1', 'Ania'), team: 'HOME' as const },
        { ...signup('p2', 'Wojtek'), team: 'AWAY' as const },
        signup('p3', 'Zenek', 1),
      ],
    };
    const text = (element: Element | null) => element?.textContent?.replace(/\s+/g, ' ').trim();
    const select = (page: HTMLElement, name: string) =>
      page.querySelector<HTMLSelectElement>(`#${name}-m1`)!;

    it('are shown to everybody by team, with assists and own goals', async () => {
      const goals = [
        goal('e1', 'HOME', ania, wojtek),
        goal('e2', 'AWAY', wojtek),
        goal('e3', 'HOME', person('p4', null), null, true),
      ];
      const { page } = await open('PLAYER', list([], [{ ...played, goals }]));

      expect(text(page.querySelector('[data-testid="goals"]'))).toBe(
        'Drużyna 1: Ania (asysta: Wojtek), Były zawodnik (samobój) Drużyna 2: Wojtek',
      );
      expect(page.querySelector('button')).toBeNull();
      expect(page.textContent).not.toContain('Wynik nie jest');
    });

    it('are added with the team of the scorer, the other one for an own goal', async () => {
      const { page, settle } = await open('ADMIN', list([], [played]));
      click(page, 'Wpisz gole');
      await settle();
      click(page, 'Dodaj gola');
      await settle();
      apollo.expectNone(AddGroupMatchGoalDocument);
      expect(page.textContent).toContain('Wybierz strzelca i drużynę.');
      // Whoever only waited did not play
      expect([...select(page, 'scorer').options].map((option) => option.text.trim())).toEqual([
        'Wybierz…',
        'Ania',
        'Wojtek',
      ]);

      pick(page, 'assistId', 'Ania');
      pick(page, 'scorerId', 'Ania');
      await settle();
      expect(select(page, 'side').value).toBe('HOME');
      expect(select(page, 'assist').value).toBe('');
      pick(page, 'assistId', 'Wojtek');
      click(page, 'Dodaj gola');
      const added = apollo.expectOne(AddGroupMatchGoalDocument);
      expect(added.operation.variables).toEqual({
        matchId: 'm1',
        goal: { side: 'HOME', scorerId: 'p1', assistId: 'p2', ownGoal: false },
      });
      const goals = [goal('e1', 'HOME', ania, wojtek)];
      added.flushData({ addGroupMatchGoal: list([], [{ ...played, goals }]) });
      await settle();
      expect(text(page.querySelector('[data-testid="goals-edited"]'))).toBe(
        'Drużyna 1: Ania (asysta: Wojtek)',
      );
      expect(select(page, 'scorer').value).toBe('');

      pick(page, 'scorerId', 'Ania');
      pick(page, 'assistId', 'Wojtek');
      page.querySelector<HTMLInputElement>('input[type="checkbox"]')!.click();
      await settle();
      expect(select(page, 'assist')).toBeNull();
      click(page, 'Dodaj gola');
      const own = apollo.expectOne(AddGroupMatchGoalDocument);
      expect(own.operation.variables['goal']).toEqual({
        side: 'AWAY',
        scorerId: 'p1',
        assistId: null,
        ownGoal: true,
      });
      own.flushData({ addGroupMatchGoal: list([], [{ ...played, goals }]) });
      await settle();

      click(page, 'Usuń gola: Ania');
      const removed = apollo.expectOne(RemoveGroupMatchGoalDocument);
      expect(removed.operation.variables).toEqual({ matchId: 'm1', goalId: 'e1' });
      removed.flushData({ removeGroupMatchGoal: list([], [played]) });
      await settle();
      expect(page.querySelector('[data-testid="goals-edited"]')).toBeNull();
    });

    it('give the result when it is missing or lower, and may be fewer', async () => {
      const goals = [goal('e1', 'HOME', ania), goal('e2', 'HOME', ania)];
      const score = (home: number, away: number) => ({
        __typename: 'GroupMatchScore' as const,
        home,
        away,
      });
      const { page, settle } = await open('ADMIN', list([], [{ ...played, goals }]));
      expect(page.textContent).toContain('Wynik nie jest jeszcze wpisany.');
      click(page, 'Ustaw wynik 2:0');
      const saved = apollo.expectOne(SetGroupMatchScoreDocument);
      expect(saved.operation.variables).toEqual({ matchId: 'm1', score: { home: 2, away: 0 } });
      saved.flushData({
        setGroupMatchScore: list([], [{ ...played, goals, score: score(2, 0) }]),
      });
      await settle();
      expect(page.textContent).not.toContain('Ustaw wynik');

      const lower = await open('ADMIN', list([], [{ ...played, goals, score: score(1, 5) }]));
      expect(lower.page.textContent).toContain('nie zgadzają się z wynikiem');
      const fewer = await open('ADMIN', list([], [{ ...played, goals, score: score(3, 5) }]));
      expect(fewer.page.textContent).toContain('Wpisane gole: 2 z 8.');
      expect(fewer.page.textContent).not.toContain('Ustaw wynik');
    });
  });

  it('suggests the first pitch for a new match and needs a day', async () => {
    const { page, settle } = await openForm('Dodaj mecz', [pitch], list([]));

    expect(field(page, 'pitchId').value).toBe('b2');
    expect(field(page, 'venue')).toBeNull();
    click(page, 'Dodaj');
    await settle();
    apollo.expectNone(CreateGroupMatchDocument);
    expect(page.querySelector('.text-destructive')?.textContent).toContain('Uzupełnij to pole');
  });

  it('changes a match also when its pitch has left the list', async () => {
    const { page, settle } = await openForm('Edytuj mecz');
    expect(field(page, 'pitchId').value).toBe('b1');
    type(page, 'note', '');
    click(page, 'Zapisz');
    const operation = apollo.expectOne(UpdateGroupMatchDocument);
    expect(operation.operation.variables).toEqual({
      matchId: 'm1',
      input: {
        date: '2099-07-05',
        time: '20:00',
        pitchId: 'b1',
        venue: null,
        playersPerTeam: 7,
        withGoalkeeper: false,
        signupLimit: 16,
        signupsEndHoursBefore: 24,
        note: null,
      },
    });
    operation.flushData({ updateGroupMatch: list([{ ...match, note: null }]) });
    await settle();

    expect(page.textContent).not.toContain('Białe koszulki');
    expect(page.querySelector('form')).toBeNull();
  });

  it('takes a typed place instead of a pitch, but not an empty one', async () => {
    const { page, settle } = await openForm('Edytuj mecz');
    pick(page, 'pitchId', 'Inne miejsce…');
    await settle();
    click(page, 'Zapisz');
    await settle();
    apollo.expectNone(UpdateGroupMatchDocument);
    expect(page.textContent).toContain('Wpisz miejsce');

    type(page, 'venue', ' Plaża  miejska ');
    click(page, 'Zapisz');
    const operation = apollo.expectOne(UpdateGroupMatchDocument);
    expect(operation.operation.variables['input']).toMatchObject({
      pitchId: null,
      venue: 'Plaża miejska',
    });
    operation.flushData({ updateGroupMatch: list([match]) });
  });

  it('needs places for two full teams; the number follows the team size until changed', async () => {
    const { page, settle } = await openForm(
      'Edytuj mecz',
      [],
      list([{ ...match, signupLimit: 14 }]),
    );
    pick(page, 'playersPerTeam', '5 na 5');
    await settle();
    expect(field(page, 'signupLimit').value).toBe('10');

    type(page, 'signupLimit', '12');
    pick(page, 'playersPerTeam', '8 na 8');
    await settle();
    expect(field(page, 'signupLimit').value).toBe('12');
    click(page, 'Zapisz');
    await settle();
    apollo.expectNone(UpdateGroupMatchDocument);
    expect(field(page, 'signupLimit').getAttribute('aria-invalid')).toBe('true');
    expect(page.textContent).toContain('Od 16');
  });

  it('deletes a match only after a confirmation', async () => {
    const { page, settle } = await openForm('Edytuj mecz');
    click(page, 'Usuń mecz');
    await settle();
    apollo.expectNone(DeleteGroupMatchDocument);
    click(page, 'Tak, usuń');
    const operation = apollo.expectOne(DeleteGroupMatchDocument);
    expect(operation.operation.variables).toEqual({ matchId: 'm1' });
    operation.flushData({ deleteGroupMatch: list([]) });
    await settle();

    expect(page.textContent).toContain('Dodaj pierwszy');
  });

  it('calls a match with sign-ups off instead of deleting it, with a reason everybody sees', async () => {
    const signed = { ...match, signups: [signup('p1', 'Ania'), signup('p2', 'Wojtek', 1)] };
    const { page, settle } = await openForm(
      'Edytuj mecz',
      [pitch],
      list([signed, { ...match, id: 'm2' }]),
    );
    expect(buttons(page)).not.toContain('Usuń mecz');
    click(page, 'Odwołaj mecz');
    await settle();
    const reason = page.querySelector<HTMLTextAreaElement>('#match-reason')!;
    reason.value = ' Boisko zalane ';
    reason.dispatchEvent(new Event('input'));
    click(page, 'Tak, odwołaj');
    const operation = apollo.expectOne(CancelGroupMatchDocument);
    expect(operation.operation.variables).toEqual({ matchId: 'm1', reason: 'Boisko zalane' });
    const cancelled = {
      ...signed,
      cancelledAt: '2099-07-01T10:00:00+02:00',
      cancellationReason: 'Boisko zalane',
    };
    operation.flushData({ cancelGroupMatch: list([cancelled, { ...match, id: 'm2' }]) });
    await settle();

    const [first, second] = page.querySelectorAll('[data-testid="upcoming"] > li');
    expect(first.textContent).toContain('Mecz odwołany');
    expect(first.textContent).toContain('Boisko zalane');
    expect(first.textContent?.replace(/\s+/g, ' ')).toContain('Byli zapisani: Ania, Wojtek');
    expect(first.querySelector('button')).toBeNull();
    // The next one that will take place shows who plays
    expect(second.querySelector('details')!.open).toBe(true);
  });

  it('shows why a match was not changed and keeps the form', async () => {
    const { page, settle } = await openForm('Edytuj mecz');
    click(page, 'Zapisz');
    apollo
      .expectOne(UpdateGroupMatchDocument)
      .graphqlErrors([{ message: 'x', extensions: { code: 'MATCH_STARTED' } }]);
    await settle();

    expect(page.querySelector('[role="alert"]')?.textContent).toContain('Mecz już się zaczął');
    expect(page.querySelector('form')).not.toBeNull();
  });

  describe('the selector', () => {
    const wojtek = {
      __typename: 'GroupMatchSelector' as const,
      playerId: 'p2',
      name: 'Wojtek',
      me: false,
    };

    it('is chosen by an admin among players with an account, or nobody', async () => {
      const { page, settle } = await open('ADMIN');
      click(page, 'Wskaż, kto wybierze składy');
      await settle();
      const select = page.querySelector<HTMLSelectElement>('#selector-m1')!;
      expect([...select.options].map((option) => option.text.trim())).toEqual([
        'Właściciel i admini',
        'Ania',
        'Wojtek',
      ]);
      select.value = 'p2';
      buttonNamed(page, 'Zapisz').click();
      const choice = apollo.expectOne(ChooseGroupMatchSelectorDocument);
      expect(choice.operation.variables).toEqual({ matchId: 'm1', playerId: 'p2' });
      choice.flushData({ chooseGroupMatchSelector: list([{ ...match, selector: wojtek }]) });
      await settle();
      expect(page.querySelector('[data-testid="selector"]')?.textContent?.trim()).toBe(
        'Składy wybiera: Wojtek',
      );

      click(page, 'Zmień wybierającego');
      await settle();
      const again = page.querySelector<HTMLSelectElement>('#selector-m1')!;
      expect(again.value).toBe('p2');
      again.value = '';
      buttonNamed(page, 'Zapisz').click();
      const nobody = apollo.expectOne(ChooseGroupMatchSelectorDocument);
      expect(nobody.operation.variables).toEqual({ matchId: 'm1', playerId: null });
      nobody.graphqlErrors([{ message: 'x', extensions: { code: 'MATCH_CANCELLED' } }]);
      await settle();
      expect(page.querySelector('[role="alert"]')).not.toBeNull();
      expect(page.querySelector('#selector-m1')).not.toBeNull();
    });

    it('is shown to members, who do not choose', async () => {
      const mine = { ...wojtek, playerId: 'p1', name: 'Ania', me: true };
      const { page } = await open('PLAYER', list([{ ...match, selector: mine }]));
      expect(page.querySelector('[data-testid="selector"]')?.textContent?.trim()).toBe(
        'Wybierasz składy na ten mecz.',
      );
      expect(buttons(page)).toEqual(['Zapisz się']);
    });
  });

  describe('the teams', () => {
    const teams = [
      { __typename: 'GroupMatchTeam' as const, side: 'HOME' as const, name: 'Biali' },
      { __typename: 'GroupMatchTeam' as const, side: 'AWAY' as const, name: null },
    ];
    const ania = { ...signup('p1', 'Ania'), team: 'HOME' as const };
    const mine = {
      __typename: 'GroupMatchSelector' as const,
      playerId: 'p1',
      name: 'Ania',
      me: true,
    };

    it('are picked and published by the selector, not only by whoever runs the group', async () => {
      const signups = [ania, signup('p2', 'Wojtek'), signup('p3', 'Zenek', 1)];
      const draft = { ...match, selector: mine, teams, signups };
      const { page, settle } = await open('PLAYER', list([draft]));
      expect(page.textContent).toContain('Składy nie są jeszcze opublikowane');
      click(page, 'Zmień składy');
      await settle();
      expect(buttons(page)).not.toContain('Zenek: Biali');

      click(page, 'Wojtek: Drużyna 2');
      const assign = apollo.expectOne(AssignToGroupMatchTeamDocument);
      expect(assign.operation.variables).toEqual({ matchId: 'm1', playerId: 'p2', side: 'AWAY' });
      const complete = {
        ...draft,
        signups: [ania, { ...signup('p2', 'Wojtek'), team: 'AWAY' as const }],
      };
      assign.flushData({ assignToGroupMatchTeam: list([complete]) });
      await settle();

      click(page, 'Opublikuj składy');
      const publish = apollo.expectOne(PublishGroupMatchLineupsDocument);
      expect(publish.operation.variables).toEqual({ matchId: 'm1', published: true });
      publish.flushData({
        publishGroupMatchLineups: list([{ ...complete, lineupsPublished: true }]),
      });
      await settle();
      click(page, 'Gotowe');
      await settle();
      const lineups = page.querySelector('[data-testid="lineups"]')!.textContent!;
      expect(lineups.replace(/\s+/g, ' ')).toContain('Biali (1)Ania Drużyna 2 (1)Wojtek');
    });

    it('are only shown to other members, also in a past match', async () => {
      const published = {
        ...match,
        lineupsPublished: true,
        teams,
        signups: [ania, { ...signup('p9', null), team: 'AWAY' as const }],
      };
      const { page } = await open('PLAYER', list([published], [{ ...published, id: 'm0' }]));
      const lineups = page.querySelectorAll('[data-testid="lineups"]');
      expect(lineups).toHaveLength(2);
      expect(lineups[1].textContent).toContain('Były zawodnik');
      expect(buttons(page)).toEqual(['Wypisz się']);
    });
  });

  describe('sign-ups', () => {
    it('lets a member sign up and withdraw at once while nobody waits', async () => {
      const { page, settle } = await open('PLAYER');
      click(page, 'Zapisz się');
      const signUp = apollo.expectOne(SignUpForGroupMatchDocument);
      expect(signUp.operation.variables).toEqual({ matchId: 'm1' });
      signUp.flushData({
        signUpForGroupMatch: list([{ ...match, signups: [signup('p1', 'Ania')] }]),
      });
      await settle();

      expect(names(page, 'confirmed')).toEqual(['Ania (Ty)']);
      expect(page.querySelector('[data-testid="my-signup"]')?.textContent).toContain('na liście');
      expect(buttons(page)).toEqual(['Wypisz się']);
      click(page, 'Wypisz się');
      apollo
        .expectOne(WithdrawFromGroupMatchDocument)
        .flushData({ withdrawFromGroupMatch: list([match]) });
      await settle();
      expect(page.textContent).toContain('Nikt się jeszcze nie zapisał');
    });

    it('asks before giving the place to somebody who waits', async () => {
      const signups = [signup('p1', 'Ania'), signup('p2', 'Wojtek', 1)];
      const { page, settle } = await open('PLAYER', list([{ ...match, signups }]));
      click(page, 'Wypisz się');
      await settle();
      apollo.expectNone(WithdrawFromGroupMatchDocument);
      click(page, 'Tak, wypisz mnie');
      apollo
        .expectOne(WithdrawFromGroupMatchDocument)
        .flushData({ withdrawFromGroupMatch: list([match]) });
    });

    it('shows the place in the queue, the waiting ones apart and nameless former players', async () => {
      const signups = [signup('p9', null), signup('p2', 'Wojtek', 1), signup('p1', 'Ania', 2)];
      const { page } = await open('PLAYER', list([{ ...match, signups }]));

      expect(names(page, 'confirmed')).toEqual(['Były zawodnik']);
      expect(names(page, 'waiting')).toEqual(['Wojtek', 'Ania (Ty)']);
      expect(page.querySelector('[data-testid="my-signup"]')?.textContent).toContain(
        '2. w kolejce',
      );
    });

    it('ends at the deadline for members, not for whoever runs the group', async () => {
      const late = { ...match, signupDeadline: '2025-07-04T20:00:00+02:00' };
      const { page, settle } = await open('ADMIN', list([late]));
      expect(page.textContent).toContain('Zapisy zakończone');
      expect(buttons(page)).not.toContain('Zapisz się');

      const select = page.querySelector<HTMLSelectElement>('select')!;
      expect([...select.options].map((option) => option.text.trim())).toEqual([
        'Ania',
        'Wojtek',
        'Zenek',
      ]);
      select.value = 'p3';
      click(page, 'Zapisz');
      const operation = apollo.expectOne(AddToGroupMatchDocument);
      expect(operation.operation.variables).toEqual({ matchId: 'm1', playerId: 'p3' });
      operation.flushData({
        addToGroupMatch: list([{ ...late, signups: [signup('p3', 'Zenek')] }]),
      });
      await settle();
      expect(names(page, 'confirmed')).toEqual(['Zenek']);
      expect([...page.querySelector('select')!.options]).toHaveLength(2);
    });

    it('lets an admin correct who played in a past match, and the teams', async () => {
      const past = {
        ...match,
        startsAt: '2025-07-05T20:00:00+02:00',
        signups: [signup('p1', 'Ania'), signup('p2', 'Wojtek', 1)],
      };
      const { page, settle } = await open('ADMIN', list([], [past]));
      click(page, 'Popraw listę i składy');
      await settle();
      expect(page.textContent).toContain('Na liście: 1');
      expect(page.textContent).toContain('Oczekujący nie wchodzą już sami');
      expect(buttons(page)).toContain('Ułóż składy');
      // Only onto the list
      expect(page.querySelector('[aria-label^="Przenieś do oczekujących"]')).toBeNull();
      click(page, 'Przenieś na listę: Wojtek');
      const moved = apollo.expectOne(MoveInGroupMatchDocument);
      moved.flushData({
        moveInGroupMatch: list(
          [],
          [{ ...past, signups: [signup('p1', 'Ania'), signup('p2', 'Wojtek')] }],
        ),
      });
      await settle();
      click(page, 'Wypisz: Ania');
      await settle();
      click(page, 'Tak, wypisz: Ania');
      apollo
        .expectOne(RemoveFromGroupMatchDocument)
        .graphqlErrors([{ message: 'x', extensions: { code: 'PLAYER_HAS_GOALS' } }]);
      await settle();
      expect(page.querySelector('[role="alert"]')?.textContent).toContain('ma w tym meczu gola');
      click(page, 'Zapisz');
      expect(apollo.expectOne(AddToGroupMatchDocument).operation.variables).toEqual({
        matchId: 'm1',
        playerId: 'p3',
      });
      click(page, 'Gotowe');
      await settle();
      expect(names(page, 'confirmed')).toEqual([]);

      const member = await open('PLAYER', list([], [past]));
      expect(member.page.querySelector('button')).toBeNull();
    });

    it('lets an admin move people and take them out after a confirmation', async () => {
      const signups = [signup('p1', 'Ania'), signup('p2', 'Wojtek', 1)];
      const { page, settle } = await open('ADMIN', list([{ ...match, signups }]));
      click(page, 'Przenieś na listę: Wojtek');
      const move = apollo.expectOne(MoveInGroupMatchDocument);
      expect(move.operation.variables).toEqual({ matchId: 'm1', playerId: 'p2', ontoList: true });
      move.graphqlErrors([{ message: 'x', extensions: { code: 'MATCH_STARTED' } }]);
      await settle();
      expect(page.querySelector('[role="alert"]')?.textContent).toContain('Mecz już się zaczął');

      click(page, 'Wypisz: Ania');
      await settle();
      apollo.expectNone(RemoveFromGroupMatchDocument);
      click(page, 'Tak, wypisz: Ania');
      const remove = apollo.expectOne(RemoveFromGroupMatchDocument);
      expect(remove.operation.variables).toEqual({ matchId: 'm1', playerId: 'p1' });
      remove.flushData({
        removeFromGroupMatch: list([{ ...match, signups: [signup('p2', 'Wojtek')] }]),
      });
      await settle();
      expect(names(page, 'confirmed')).toEqual(['Wojtek']);
      expect(page.querySelector('[role="alert"]')).toBeNull();
    });
  });
});
