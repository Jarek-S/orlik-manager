import { signal, type Type } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { ApolloTestingController, ApolloTestingModule } from 'apollo-angular/testing';
import pl from '../../../../public/i18n/pl.json';
import { Session } from '../../core/auth/session';
import {
  AddPlayerDocument,
  CloseGroupDocument,
  CreateGroupDocument,
  DeleteFormerPlayerDocument,
  DeleteGroupDocument,
  DetachPlayerAccountDocument,
  GroupDocument,
  GroupInvitationsDocument,
  type GroupQuery,
  HandOverGroupDocument,
  InvitePlayerDocument,
  LeaveGroupDocument,
  RemovePlayerDocument,
  ReopenGroupDocument,
  RestorePlayerDocument,
  RevokeInvitationDocument,
  SetAdminDocument,
  UpdatePlayerDocument,
} from './groups.generated';
import { MyGroupsDocument } from './my-groups.generated';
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
    /** Renders an answer to a request made on opening; `settle` would also wait for the query it sets off. */
    const step = async () => {
      await new Promise((resolve) => setTimeout(resolve));
      fixture.detectChanges();
    };
    return { page: fixture.nativeElement as HTMLElement, settle, step };
  }

  describe('MyGroups', () => {
    it('links to each group and names the role in it', async () => {
      const { page, settle } = create(MyGroups);
      apollo.expectOne(MyGroupsDocument).flushData({
        myGroups: [
          {
            __typename: 'Group',
            id: GROUP_ID,
            name: 'Czwartkowa',
            myRole: 'OWNER',
            closedAt: null,
          },
          {
            __typename: 'Group',
            id: 'g2',
            name: 'Dawna',
            myRole: 'PLAYER',
            closedAt: '2026-12-01T12:00:00+01:00',
          },
        ],
      });
      await settle();

      const link = page.querySelector<HTMLAnchorElement>('li a')!;
      expect(link.getAttribute('href')).toBe(`/groups/${GROUP_ID}`);
      expect(link.textContent).toContain('Czwartkowa');
      expect(link.textContent).toContain('właściciel');
      expect(link.textContent).not.toContain('zamknięta');
      expect(page.querySelectorAll('li a')[1].textContent).toContain('zamknięta');
    });

    it('invites someone without a group to create one', async () => {
      const { page, settle } = create(MyGroups);
      apollo.expectOne(MyGroupsDocument).flushData({ myGroups: [] });
      await settle();

      expect(page.textContent).toContain('Nie należysz do żadnej grupy.');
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
          closedAt: null,
          players: [
            {
              id: 'p1',
              displayName: 'Ania',
              shirtNumber: 7,
              role: 'OWNER',
              me: false,
              hasAccount: true,
              details: null,
            },
            {
              id: 'p2',
              displayName: 'Jan',
              shirtNumber: null,
              role: 'PLAYER',
              me: true,
              hasAccount: true,
              details: { birthYear: 1985, heightCm: 180, weightKg: null, shared: false },
            },
          ],
          formerPlayers: null,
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
      expect(players).toEqual(['7 Ania właściciel', 'Jan (Ty)1985 · 180 cm']);
      const buttons = [...page.querySelectorAll('button')].map(
        (item) => item.getAttribute('aria-label') ?? item.textContent?.trim(),
      );
      expect(buttons).toEqual(['Opuść grupę', 'Edytuj: Jan']);
    });

    it('lets a member change only their own profile and choose who sees the details', async () => {
      const { page, settle } = create(GroupPage, { id: GROUP_ID });
      apollo.expectOne(GroupDocument).flushData(group());
      await settle();
      page.querySelector<HTMLButtonElement>('[aria-label="Edytuj: Jan"]')!.click();
      await settle();
      const buttons = [...page.querySelectorAll('form button')].map((item) =>
        item.textContent?.trim(),
      );
      expect(buttons).toEqual(['Zapisz', 'Anuluj']);

      const number = page.querySelector<HTMLInputElement>('[formcontrolname="shirtNumber"]')!;
      number.value = '10';
      number.dispatchEvent(new Event('input'));
      const weight = page.querySelector<HTMLInputElement>('[formcontrolname="weightKg"]')!;
      weight.value = '8';
      weight.dispatchEvent(new Event('input'));
      const [onlyMe, wholeGroup] = page.querySelectorAll<HTMLInputElement>('[type="radio"]');
      expect(onlyMe.checked).toBe(true);
      wholeGroup.click();
      const submit = page.querySelector<HTMLButtonElement>('button[type="submit"]')!;
      submit.click();
      await settle();
      apollo.expectNone(UpdatePlayerDocument);
      expect(page.querySelector('form')?.textContent).toContain('Waga: od 20 do 250 kg.');

      weight.value = '82';
      weight.dispatchEvent(new Event('input'));
      submit.click();
      const operation = apollo.expectOne(UpdatePlayerDocument);
      expect(operation.operation.variables).toEqual({
        playerId: 'p2',
        input: {
          displayName: 'Jan',
          shirtNumber: 10,
          details: { birthYear: 1985, heightCm: 180, weightKg: 82 },
        },
        shareDetails: true,
      });
      const [owner, jan] = group().group.players;
      operation.flushData({
        updatePlayer: group({ players: [owner, { ...jan, shirtNumber: 10 }] }).group,
      });
      await settle();

      expect(page.querySelector('form')).toBeNull();
      expect(page.querySelector('[data-testid="players"]')?.textContent).toMatch(/10\s*Jan/);
    });

    it('changes nothing in a closed group', async () => {
      const { page, settle } = create(GroupPage, { id: GROUP_ID });
      apollo.expectOne(GroupDocument).flushData(group({ closedAt: '2026-12-30T12:00:00+01:00' }));
      await settle();

      expect(page.querySelector('[aria-label^="Edytuj"]')).toBeNull();
    });

    it('lets a member leave after a confirmation and shows them their groups', async () => {
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
      const { page, settle } = create(GroupPage, { id: GROUP_ID });
      apollo.expectOne(GroupDocument).flushData(group());
      await settle();
      page.querySelector<HTMLButtonElement>('app-leave-group button')!.click();
      await settle();
      apollo.expectNone(LeaveGroupDocument);
      expect(page.textContent).toContain('Opuścić grupę?');
      page.querySelector<HTMLButtonElement>('app-leave-group button')!.click();
      const operation = apollo.expectOne(LeaveGroupDocument);
      expect(operation.operation.variables).toEqual({ groupId: GROUP_ID });
      operation.flushData({ leaveGroup: true });
      await settle();

      expect(navigate).toHaveBeenCalledWith(['/'], { replaceUrl: true });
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
        details: { birthYear: null, heightCm: null, weightKg: null, shared: false },
      };
      const players = [...group().group.players, managed];

      async function open(
        button: string,
        { myRole = 'ADMIN' as 'ADMIN' | 'OWNER', expiresAt = '' } = {},
      ) {
        const { page, settle, step } = create(GroupPage, { id: GROUP_ID });
        apollo.expectOne(GroupDocument).flushData(group({ myRole, players }));
        await step();
        const invitations = apollo.expectOne(GroupInvitationsDocument);
        expect(invitations.operation.variables).toEqual({ groupId: GROUP_ID });
        invitations.flushData({
          groupInvitations: expiresAt ? [{ playerId: 'p3', expiresAt }] : [],
        });
        await settle();
        click(page, button);
        await settle();
        return { page, settle, step };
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

        expect(names(page).at(-1)).toBe('10 Marek bez konta Zaproś');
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
          input: {
            displayName: 'Wojtas',
            shirtNumber: null,
            details: { birthYear: null, heightCm: null, weightKg: null },
          },
          shareDetails: null,
        });
        const changed = { ...managed, displayName: 'Wojtas', shirtNumber: null };
        operation.flushData({
          updatePlayer: group({ myRole: 'ADMIN', players: [...players.slice(0, 2), changed] })
            .group,
        });
        await settle();

        expect(page.querySelector('form')).toBeNull();
        expect(names(page).at(-1)).toBe('Wojtas bez konta Zaproś');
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

      const former = { id: 'p2', displayName: 'Jan', leftAt: '2026-12-24T12:00:00+01:00' };

      it('removes a player with an account, who joins the former players', async () => {
        const { page, settle } = await open('Edytuj: Jan');
        expect(page.querySelector('app-former-players')).toBeNull();
        click(page, 'Usuń z grupy');
        await settle();
        apollo.expectNone(RemovePlayerDocument);
        expect(page.textContent).toContain('trafi do byłych zawodników');
        click(page, 'Tak, usuń');

        const operation = apollo.expectOne(RemovePlayerDocument);
        expect(operation.operation.variables).toEqual({ playerId: 'p2' });
        const rest = [players[0], managed];
        operation.flushData({
          removePlayer: group({ myRole: 'ADMIN', players: rest, formerPlayers: [former] }).group,
        });
        await settle();

        expect(names(page)).toHaveLength(2);
        expect(page.querySelector('app-former-players')?.textContent).toContain(
          'Byli zawodnicy (1)',
        );
      });

      async function openFormer() {
        const opened = create(GroupPage, { id: GROUP_ID });
        apollo
          .expectOne(GroupDocument)
          .flushData(group({ myRole: 'OWNER', players: [players[0]], formerPlayers: [former] }));
        await opened.step();
        apollo.expectOne(GroupInvitationsDocument).flushData({ groupInvitations: [] });
        await opened.settle();
        return opened;
      }

      it('restores a former player', async () => {
        const { page, settle } = await openFormer();
        click(page, 'Przywróć: Jan');
        const operation = apollo.expectOne(RestorePlayerDocument);
        expect(operation.operation.variables).toEqual({ playerId: 'p2' });
        const restored = { ...players[1], hasAccount: false, me: false };
        operation.flushData({
          restorePlayer: group({
            myRole: 'OWNER',
            players: [players[0], restored],
            formerPlayers: [],
          }).group,
        });
        await settle();

        expect(names(page)[1]).toBe('Jan 1985 · 180 cm bez konta Zaproś');
        expect(page.querySelector('app-former-players')).toBeNull();
      });

      it('shows why a former player was not restored', async () => {
        const { page, settle } = await openFormer();
        click(page, 'Przywróć: Jan');
        apollo
          .expectOne(RestorePlayerDocument)
          .graphqlErrors([
            { message: 'x', extensions: { code: 'GROUP_FULL', parameters: { max: 100 } } },
          ]);
        await settle();

        expect(page.querySelector('[role="alert"]')?.textContent).toContain('Grupa jest pełna');
      });

      it('deletes a former player for good only after a confirmation', async () => {
        const { page, settle } = await openFormer();
        click(page, 'Usuń na stałe: Jan');
        await settle();
        apollo.expectNone(DeleteFormerPlayerDocument);
        click(page, 'Tak, usuń na stałe');
        const operation = apollo.expectOne(DeleteFormerPlayerDocument);
        expect(operation.operation.variables).toEqual({ playerId: 'p2' });
        operation.flushData({
          deleteFormerPlayer: group({
            myRole: 'OWNER',
            players: [players[0]],
            formerPlayers: [],
          }).group,
        });
        await settle();

        expect(page.querySelector('app-former-players')).toBeNull();
      });

      it('detaches the account of a player only after a confirmation', async () => {
        const { page, settle } = await open('Edytuj: Jan');
        click(page, 'Odłącz konto');
        await settle();
        apollo.expectNone(DetachPlayerAccountDocument);
        expect(page.textContent).toContain('straci dostęp do grupy');
        click(page, 'Tak, odłącz');

        const operation = apollo.expectOne(DetachPlayerAccountDocument);
        expect(operation.operation.variables).toEqual({ playerId: 'p2' });
        const detached = { ...players[1], hasAccount: false, me: false };
        operation.flushData({
          detachPlayerAccount: group({ myRole: 'ADMIN', players: [players[0], detached, managed] })
            .group,
        });
        await settle();

        expect(names(page)[1]).toBe('Jan 1985 · 180 cm bez konta Zaproś');
      });

      it('lets the owner make a member an admin and then hand the group over', async () => {
        const { page, settle } = await open('Edytuj: Jan', { myRole: 'OWNER' });
        expect(page.textContent).not.toContain('Przekaż grupę');
        click(page, 'Mianuj adminem');
        await settle();
        apollo.expectNone(SetAdminDocument);
        click(page, 'Tak, mianuj');
        const grant = apollo.expectOne(SetAdminDocument);
        expect(grant.operation.variables).toEqual({ playerId: 'p2', admin: true });
        const admin = { ...players[1], me: false, role: 'ADMIN' as const };
        grant.flushData({
          setAdmin: group({ myRole: 'OWNER', players: [players[0], admin, managed] }).group,
        });
        await settle();
        expect(names(page)[1]).toBe('Jan 1985 · 180 cmadmin');

        click(page, 'Edytuj: Jan');
        await settle();
        expect(page.textContent).toContain('Odbierz rolę admina');
        click(page, 'Przekaż grupę');
        await settle();
        click(page, 'Tak, przekaż');
        const handOver = apollo.expectOne(HandOverGroupDocument);
        expect(handOver.operation.variables).toEqual({ playerId: 'p2' });
        const owners = [
          { ...players[0], role: 'ADMIN' as const },
          { ...admin, role: 'OWNER' as const },
        ];
        handOver.flushData({
          handOverGroup: group({ myRole: 'ADMIN', players: owners }).group,
        });
        await settle();

        expect(names(page)[1]).toBe('Jan 1985 · 180 cmwłaściciel');
        expect(page.querySelector('app-leave-group')).not.toBeNull();
      });

      const closedAt = '2026-12-30T12:00:00+01:00';
      const formerPlayers = [
        { id: 'p4', displayName: 'Marek', leftAt: '2026-12-01T12:00:00+01:00' },
      ];

      it('lets the owner close the group after a confirmation and open it again', async () => {
        const { page, settle, step } = await open('Zamknij grupę', { myRole: 'OWNER' });
        apollo.expectNone(CloseGroupDocument);
        click(page, 'Tak, zamknij grupę');
        const closing = apollo.expectOne(CloseGroupDocument);
        expect(closing.operation.variables).toEqual({ groupId: GROUP_ID });
        closing.flushData({
          closeGroup: group({ myRole: 'OWNER', players, formerPlayers, closedAt }).group,
        });
        await settle();

        expect(page.querySelector('[data-testid="closed"]')?.textContent).toContain('30 grudnia');
        // Nothing left to change
        const buttons = [...page.querySelectorAll('button')].map((item) =>
          item.textContent?.trim(),
        );
        expect(buttons).toEqual(['Otwórz ponownie', 'Usuń grupę na stałe']);
        expect(page.textContent).toContain('Byli zawodnicy (1)');

        click(page, 'Otwórz ponownie');
        apollo
          .expectOne(ReopenGroupDocument)
          .flushData({ reopenGroup: group({ myRole: 'OWNER', players }).group });
        await step();
        apollo.expectOne(GroupInvitationsDocument).flushData({ groupInvitations: [] });
        await settle();
        expect(page.querySelector('[data-testid="closed"]')).toBeNull();
        expect(page.textContent).toContain('Dodaj zawodnika');
      });

      it('deletes a closed group only after its name is typed', async () => {
        const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
        const { page, settle } = create(GroupPage, { id: GROUP_ID });
        apollo.expectOne(GroupDocument).flushData(group({ myRole: 'OWNER', players, closedAt }));
        await settle();
        click(page, 'Usuń grupę na stałe');
        await settle();

        const field = page.querySelector<HTMLInputElement>('#delete-group-name')!;
        const confirm = page.querySelector<HTMLButtonElement>('button[type="submit"]')!;
        const typeName = async (name: string) => {
          field.value = name;
          field.dispatchEvent(new Event('input'));
          await settle();
        };
        await typeName('Czwartk');
        expect(confirm.disabled).toBe(true);
        field.form!.dispatchEvent(new Event('submit', { cancelable: true }));
        apollo.expectNone(DeleteGroupDocument);

        await typeName('Czwartkowa ');
        expect(confirm.disabled).toBe(false);
        confirm.click();
        const operation = apollo.expectOne(DeleteGroupDocument);
        expect(operation.operation.variables).toEqual({ groupId: GROUP_ID });
        operation.flushData({ deleteGroup: true });
        await settle();
        expect(navigate).toHaveBeenCalledWith(['/'], { replaceUrl: true });
      });

      it('shows a closed group to an admin, who can only leave it', async () => {
        const { page, settle } = create(GroupPage, { id: GROUP_ID });
        apollo.expectOne(GroupDocument).flushData(group({ myRole: 'ADMIN', players, closedAt }));
        await settle();

        const buttons = [...page.querySelectorAll('button')].map((item) =>
          item.textContent?.trim(),
        );
        expect(buttons).toEqual(['Opuść grupę']);
        expect(page.textContent).toContain('dopóki właściciel nie otworzy');
      });

      it('leaves roles to the owner', async () => {
        const { page } = await open('Edytuj: Jan');

        expect(page.textContent).toContain('Usuń z grupy');
        expect(page.textContent).not.toContain('Mianuj adminem');
      });

      it('never offers taking the owner out', async () => {
        const { page } = await open('Edytuj: Ania', { myRole: 'OWNER' });

        expect(page.querySelector('form')).not.toBeNull();
        expect(page.textContent).not.toContain('Odłącz konto');
        expect(page.textContent).not.toContain('Usuń z grupy');
      });

      const later = () => new Date(Date.now() + 3 * 24 * 60 * 60 * 1000).toISOString();

      it.each(['', '2026-01-02T12:00:00+01:00'])(
        'creates a link at once when none is valid (%s)',
        async (expiresAt) => {
          const { page, settle, step } = await open('Zaproś: Wojtek', { expiresAt });
          const operation = apollo.expectOne(InvitePlayerDocument);
          expect(operation.operation.variables).toEqual({ playerId: 'p3' });
          operation.flushData({
            invitePlayer: { token: 'secret', invitation: { playerId: 'p3', expiresAt: later() } },
          });
          await step();

          expect(page.querySelector<HTMLInputElement>('app-copy-link input')!.value).toBe(
            `${location.origin}/invite/secret`,
          );
          click(page, 'Zamknij');
          await settle();
          expect(names(page).at(-1)).toMatch(/^9 Wojtek zaproszenie do \d+\.\d+ Zaproś$/);
        },
      );

      it('does not replace a waiting link unasked and takes it back', async () => {
        const { page, settle } = await open('Zaproś: Wojtek', { expiresAt: later() });
        apollo.expectNone(InvitePlayerDocument);
        expect(page.textContent).toContain('Link czeka na użycie');
        click(page, 'Cofnij zaproszenie');
        apollo.expectOne(RevokeInvitationDocument).flushData({ revokeInvitation: true });
        await settle();

        expect(names(page).at(-1)).toBe('9 Wojtek bez konta Zaproś');
      });

      it('shows why the link was not created and lets one try again', async () => {
        const { page, step } = await open('Zaproś: Wojtek');
        apollo
          .expectOne(InvitePlayerDocument)
          .graphqlErrors([{ message: 'x', extensions: { code: 'PLAYER_HAS_ACCOUNT' } }]);
        await step();

        expect(page.querySelector('[role="alert"]')?.textContent).toContain('nie ma jeszcze konta');
        click(page, 'Utwórz nowy link');
        apollo.expectOne(InvitePlayerDocument);
      });
    });
  });
});
