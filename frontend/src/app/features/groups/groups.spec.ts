import { signal, type Type } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { ApolloTestingController, ApolloTestingModule } from 'apollo-angular/testing';
import pl from '../../../../public/i18n/pl.json';
import { Session } from '../../core/auth/session';
import {
  AddPlayerDocument,
  CreateGroupDocument,
  GroupDocument,
  type GroupQuery,
  MyGroupsDocument,
  RemovePlayerDocument,
  UpdatePlayerDocument,
} from '../../core/graphql/generated';
import { CreateGroup } from './create-group';
import { GroupPage } from './group-page';
import { MyGroups } from './my-groups';

const GROUP_ID = '0193a0b4-7c3e-7d2a-9f1e-3b5c6d7e8f90';

describe('groups', () => {
  let apollo: ApolloTestingController;
  const firstName = signal<string | null>('Anna');

  beforeEach(() => {
    firstName.set('Anna');
    TestBed.configureTestingModule({
      imports: [
        ApolloTestingModule,
        TranslocoTestingModule.forRoot({
          langs: { pl },
          translocoConfig: { availableLangs: ['pl'], defaultLang: 'pl' },
        }),
      ],
      providers: [provideRouter([]), { provide: Session, useValue: { firstName } }],
    });
    apollo = TestBed.inject(ApolloTestingController);
  });

  afterEach(() => apollo.verify());

  function create<T>(component: Type<T>, inputs: Record<string, unknown> = {}) {
    const fixture = TestBed.createComponent(component);
    for (const [name, value] of Object.entries(inputs)) {
      fixture.componentRef.setInput(name, value);
    }
    fixture.detectChanges();
    const settle = async () => {
      await fixture.whenStable();
      fixture.detectChanges();
    };
    return { page: fixture.nativeElement as HTMLElement, settle };
  }

  describe('MyGroups', () => {
    it('links to each group and names the role in it', async () => {
      const { page, settle } = create(MyGroups);
      apollo.expectOne(MyGroupsDocument).flushData({
        myGroups: [{ __typename: 'Group', id: GROUP_ID, name: 'Czwartkowa', myRole: 'OWNER' }],
      });
      await settle();

      const link = page.querySelector<HTMLAnchorElement>('li a')!;
      expect(link.getAttribute('href')).toBe(`/groups/${GROUP_ID}`);
      expect(link.textContent).toContain('Czwartkowa');
      expect(link.textContent).toContain('właściciel');
    });

    it('invites someone without a group to create one', async () => {
      const { page, settle } = create(MyGroups);
      apollo.expectOne(MyGroupsDocument).flushData({ myGroups: [] });
      await settle();

      expect(page.textContent).toContain('Nie należysz jeszcze do żadnej grupy.');
      expect(page.querySelector('a[href="/groups/new"]')).not.toBeNull();
    });
  });

  describe('CreateGroup', () => {
    function field(page: HTMLElement, name: string) {
      return page.querySelector<HTMLInputElement>(`[formcontrolname="${name}"]`)!;
    }

    function fill(page: HTMLElement, name: string, value: string) {
      field(page, name).value = value;
      field(page, name).dispatchEvent(new Event('input'));
    }

    function submit(page: HTMLElement) {
      page.querySelector<HTMLButtonElement>('button[type="submit"]')!.click();
    }

    it('suggests the first name, creates the group and opens it', async () => {
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
      const { page, settle } = create(CreateGroup);
      await settle();
      expect(field(page, 'ownerName').value).toBe('Anna');

      fill(page, 'name', 'Czwartkowa  ekipa ');
      submit(page);
      const operation = apollo.expectOne(CreateGroupDocument);
      expect(operation.operation.variables).toEqual({
        input: { name: 'Czwartkowa ekipa', ownerName: 'Anna' },
      });
      operation.flushData({ createGroup: { __typename: 'Group', id: GROUP_ID } });
      await settle();

      expect(navigate).toHaveBeenCalledWith(['/groups', GROUP_ID], { replaceUrl: true });
    });

    it('suggests nothing without a first name and sends nothing without both names', async () => {
      firstName.set(null);
      const { page, settle } = create(CreateGroup);
      await settle();
      expect(field(page, 'ownerName').value).toBe('');

      submit(page);
      await settle();

      apollo.expectNone(CreateGroupDocument);
      expect(field(page, 'name').getAttribute('aria-invalid')).toBe('true');
      expect(field(page, 'ownerName').getAttribute('aria-invalid')).toBe('true');
    });

    it('shows why the group was not created and keeps the form', async () => {
      const { page, settle } = create(CreateGroup);
      await settle();
      fill(page, 'name', 'Ekipa');
      submit(page);
      apollo
        .expectOne(CreateGroupDocument)
        .graphqlErrors([{ message: 'x', extensions: { code: 'INVALID_INPUT' } }]);
      await settle();

      expect(page.querySelector('[role="alert"]')?.textContent).toContain(
        'Niektóre wartości są niepoprawne',
      );
      expect(field(page, 'name').value).toBe('Ekipa');
      expect(page.querySelector<HTMLButtonElement>('button[type="submit"]')!.disabled).toBe(false);
    });
  });

  describe('GroupPage', () => {
    /** Apollo needs `__typename` to match the fragment; the generated types leave it out. */
    function group(overrides: Partial<GroupQuery['group']> = {}): GroupQuery {
      const typename = { __typename: 'Group' };
      return {
        group: {
          ...typename,
          id: GROUP_ID,
          name: 'Czwartkowa',
          myRole: 'PLAYER',
          players: [
            {
              id: 'p1',
              displayName: 'Ania',
              shirtNumber: 7,
              role: 'OWNER',
              me: false,
              hasAccount: true,
            },
            {
              id: 'p2',
              displayName: 'Jan',
              shirtNumber: null,
              role: 'PLAYER',
              me: true,
              hasAccount: true,
            },
          ],
          ...overrides,
        },
      };
    }

    it('shows the players, who runs the group and which one is me', async () => {
      const { page, settle } = create(GroupPage, { id: GROUP_ID });
      const operation = apollo.expectOne(GroupDocument);
      expect(operation.operation.variables).toEqual({ id: GROUP_ID });
      operation.flushData(group());
      await settle();

      expect(page.querySelector('h1')?.textContent).toContain('Czwartkowa');
      expect(page.querySelector('[data-testid="my-role"]')?.textContent).toContain('zawodnik');
      const players = [...page.querySelectorAll('[data-testid="players"] li')].map((item) =>
        item.textContent?.replace(/\s+/g, ' ').trim(),
      );
      expect(players).toEqual(['7 Ania właściciel', 'Jan (Ty)']);
      expect(page.querySelector('main button, section button')).toBeNull();
    });

    it('tells an operator that they are not a member', async () => {
      const { page, settle } = create(GroupPage, { id: GROUP_ID });
      apollo.expectOne(GroupDocument).flushData(group({ myRole: null }));
      await settle();

      expect(page.querySelector('[data-testid="my-role"]')?.textContent).toContain('operator');
    });

    it('says when there is no such group', async () => {
      const { page, settle } = create(GroupPage, { id: GROUP_ID });
      apollo
        .expectOne(GroupDocument)
        .graphqlErrors([{ message: 'x', extensions: { code: 'NOT_FOUND' } }]);
      await settle();

      expect(page.textContent).toContain('Nie udało się wczytać grupy.');
      expect(page.querySelector('[role="alert"]')?.textContent).toContain('Nie znaleziono');
    });

    describe('for whoever runs the group', () => {
      const managed = {
        id: 'p3',
        displayName: 'Wojtek',
        shirtNumber: 9,
        role: 'PLAYER' as const,
        me: false,
        hasAccount: false,
      };
      const players = [...group().group.players, managed];

      async function open(button: string) {
        const { page, settle } = create(GroupPage, { id: GROUP_ID });
        apollo.expectOne(GroupDocument).flushData(group({ myRole: 'ADMIN', players }));
        await settle();
        click(page, button);
        await settle();
        return { page, settle };
      }

      function click(page: HTMLElement, name: string) {
        [...page.querySelectorAll('button')]
          .find(
            (button) => (button.getAttribute('aria-label') ?? button.textContent?.trim()) === name,
          )!
          .click();
      }

      function type(page: HTMLElement, control: string, value: string) {
        const field = page.querySelector<HTMLInputElement>(`[formcontrolname="${control}"]`)!;
        field.value = value;
        field.dispatchEvent(new Event('input'));
      }

      function names(page: HTMLElement) {
        return [...page.querySelectorAll('[data-testid="players"] li')].map((item) =>
          item.textContent?.replace(/\s+/g, ' ').trim(),
        );
      }

      it('adds players one after another', async () => {
        const { page, settle } = await open('Dodaj zawodnika');
        type(page, 'displayName', ' Marek ');
        type(page, 'shirtNumber', '10');
        click(page, 'Dodaj');

        const operation = apollo.expectOne(AddPlayerDocument);
        expect(operation.operation.variables).toEqual({
          groupId: GROUP_ID,
          input: { displayName: 'Marek', shirtNumber: 10 },
        });
        const added = { ...managed, id: 'p4', displayName: 'Marek', shirtNumber: 10 };
        operation.flushData({
          addPlayer: group({ myRole: 'ADMIN', players: [...players, added] }).group,
        });
        await settle();

        expect(names(page).at(-1)).toBe('10 Marek bez konta');
        expect(page.querySelector<HTMLInputElement>('[formcontrolname="displayName"]')!.value).toBe(
          '',
        );
        expect(page.querySelector('[aria-invalid="true"]')).toBeNull();
      });

      it('points out a repeated name and number but does not refuse them', async () => {
        const { page, settle } = await open('Dodaj zawodnika');
        type(page, 'displayName', 'wojtek');
        type(page, 'shirtNumber', '7');
        await settle();

        expect(page.textContent).toContain('„Wojtek” już jest w grupie');
        expect(page.textContent).toContain('Numer 7 ma już Ania.');
        click(page, 'Dodaj');
        apollo.expectOne(AddPlayerDocument);
      });

      it('sends nothing without a name or with a wrong number', async () => {
        const { page, settle } = await open('Dodaj zawodnika');
        type(page, 'shirtNumber', '100');
        click(page, 'Dodaj');
        await settle();

        apollo.expectNone(AddPlayerDocument);
        expect(page.textContent).toContain('Wpisz imię lub pseudonim');
        expect(page.textContent).toContain('od 1 do 99');
      });

      it('changes a player and takes the number away', async () => {
        const { page, settle } = await open('Edytuj: Wojtek');
        type(page, 'displayName', 'Wojtas');
        type(page, 'shirtNumber', '');
        click(page, 'Zapisz');

        const operation = apollo.expectOne(UpdatePlayerDocument);
        expect(operation.operation.variables).toEqual({
          playerId: 'p3',
          input: { displayName: 'Wojtas', shirtNumber: null },
        });
        const changed = { ...managed, displayName: 'Wojtas', shirtNumber: null };
        operation.flushData({
          updatePlayer: group({ myRole: 'ADMIN', players: [...players.slice(0, 2), changed] })
            .group,
        });
        await settle();

        expect(page.querySelector('form')).toBeNull();
        expect(names(page).at(-1)).toBe('Wojtas bez konta');
      });

      it('removes a player without an account only after a confirmation', async () => {
        const { page, settle } = await open('Edytuj: Wojtek');
        click(page, 'Usuń z grupy');
        await settle();
        apollo.expectNone(RemovePlayerDocument);
        click(page, 'Tak, usuń');

        const operation = apollo.expectOne(RemovePlayerDocument);
        expect(operation.operation.variables).toEqual({ playerId: 'p3' });
        operation.flushData({
          removePlayer: group({ myRole: 'ADMIN', players: players.slice(0, 2) }).group,
        });
        await settle();

        expect(names(page)).toHaveLength(2);
      });

      it('does not offer removing a player with an account', async () => {
        const { page } = await open('Edytuj: Jan');

        expect(page.querySelector('form')).not.toBeNull();
        expect(page.textContent).not.toContain('Usuń z grupy');
      });
    });
  });
});
