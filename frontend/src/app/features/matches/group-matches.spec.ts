import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { ApolloTestingController, ApolloTestingModule } from 'apollo-angular/testing';
import pl from '../../../../public/i18n/pl.json';
import {
  CreateGroupMatchDocument,
  DeleteGroupMatchDocument,
  GroupMatchesDocument,
  type GroupMatchFieldsFragment,
  GroupPitchesDocument,
  type GroupRole,
  UpdateGroupMatchDocument,
} from '../../core/graphql/generated';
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
      group: { __typename: 'Group', id: 'g1', name: 'Czwartkowa', myRole, closedAt },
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
    expect(text).toContain('7 na 7 · bez bramkarza · miejsca: 16');
    expect(text).toContain('Zapisy do: sobota, 4 lipca 2099 20:00');
    expect(text).toContain('Białe koszulki');
    expect(text).not.toContain('Stara hala');
    expect(page.querySelector('[data-testid="past"]')?.textContent).toContain('Stara hala');
    expect(page.querySelector('button')).toBeNull();
  });

  it('changes nothing in a closed group, nor a match that has started', async () => {
    const closed = await open('OWNER', list([match]), '2026-12-01T12:00:00+01:00');
    expect(closed.page.querySelector('button')).toBeNull();

    const started = { ...match, startsAt: new Date(Date.now() - 60_000).toISOString() };
    const { page } = await open('OWNER', list([started]));
    expect([...page.querySelectorAll('button')].map((b) => b.textContent?.trim())).toEqual([
      'Dodaj mecz',
    ]);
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
});
