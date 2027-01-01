import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { ApolloTestingController, ApolloTestingModule } from 'apollo-angular/testing';
import pl from '../../../../public/i18n/pl.json';
import { Session } from '../../core/auth/session';
import { DeleteAccountDocument, MeDocument, type MeQuery } from './me.generated';
import { type GroupRole } from '../groups/groups.generated';
import { MyGroupsDocument } from '../groups/my-groups.generated';
import { MyAccount } from './my-account';

describe('MyAccount', () => {
  let apollo: ApolloTestingController;
  const session = { signedIn: signal(true), forget: vi.fn() };

  beforeEach(() => {
    session.forget.mockClear();
    TestBed.configureTestingModule({
      imports: [
        MyAccount,
        ApolloTestingModule,
        TranslocoTestingModule.forRoot({
          langs: { pl },
          translocoConfig: { availableLangs: ['pl'], defaultLang: 'pl' },
        }),
      ],
      providers: [provideRouter([]), { provide: Session, useValue: session }],
    });
    apollo = TestBed.inject(ApolloTestingController);
  });

  afterEach(() => apollo.verify());

  async function render(
    answer: (operation: ReturnType<ApolloTestingController['expectOne']>) => void,
  ) {
    const fixture = TestBed.createComponent(MyAccount);
    fixture.detectChanges();
    answer(apollo.expectOne(MeDocument));
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  function me(overrides: Partial<MeQuery['me']> = {}): MeQuery {
    return {
      me: {
        id: '0193a0b4-7c3e-7d2a-9f1e-3b5c6d7e8f90',
        email: 'anna@example.com',
        emailVerified: true,
        operator: false,
        ...overrides,
      },
    };
  }

  it('shows the e-mail address and whether it is verified', async () => {
    const page = await render((operation) => operation.flushData(me()));

    expect(page.querySelector('[data-testid="email"]')?.textContent).toContain('anna@example.com');
    expect(page.textContent).toContain('(potwierdzony)');
    expect(page.textContent).not.toContain('operator platformy');
  });

  it('shows the operator role', async () => {
    const page = await render((operation) =>
      operation.flushData(me({ operator: true, emailVerified: false })),
    );

    expect(page.textContent).toContain('(niepotwierdzony)');
    expect(page.textContent).toContain('operator platformy');
  });

  it('tells the user why the account cannot be loaded', async () => {
    const page = await render((operation) =>
      operation.graphqlErrors([
        { message: 'Access denied', extensions: { code: 'ACCESS_DENIED' } },
      ]),
    );

    expect(page.textContent).toContain('Nie udało się pobrać danych konta.');
    expect(page.querySelector('[role="alert"]')?.textContent).toBe('Nie masz do tego dostępu.');
  });

  describe('deleting the account', () => {
    /** The page after "Usuń konto", with the roles the user has in their groups. */
    async function ask(roles: GroupRole[], overrides: Partial<MeQuery['me']> = {}) {
      const fixture = TestBed.createComponent(MyAccount);
      const page = fixture.nativeElement as HTMLElement;
      const settle = async () => {
        await fixture.whenStable();
        fixture.detectChanges();
      };
      fixture.detectChanges();
      apollo.expectOne(MeDocument).flushData(me(overrides));
      await settle();
      button(page, 'Usuń konto').click();
      apollo.expectOne(MyGroupsDocument).flushData({
        myGroups: roles.map((myRole, i) => ({
          id: `g${i}`,
          name: `Grupa ${i}`,
          myRole,
          closedAt: null,
        })),
      });
      await settle();
      return { page, settle };
    }

    function button(page: HTMLElement, text: string): HTMLButtonElement {
      return [...page.querySelectorAll('button')].find((b) => b.textContent?.trim() === text)!;
    }

    function type(page: HTMLElement, email: string): void {
      const field = page.querySelector<HTMLInputElement>('#delete-account-email')!;
      field.value = email;
      field.dispatchEvent(new Event('input'));
    }

    it('names the groups to hand over first and offers nothing more', async () => {
      const { page } = await ask(['PLAYER', 'OWNER']);

      const links = [...page.querySelectorAll('[data-testid="owned-groups"] a')];
      expect(links.map((a) => [a.textContent, a.getAttribute('href')])).toEqual([
        ['Grupa 1', '/groups/g1'],
      ]);
      expect(page.querySelector('form')).toBeNull();
    });

    it('needs the own e-mail address, then deletes, signs out and says so', async () => {
      const { page, settle } = await ask(['ADMIN']);
      const confirm = button(page, 'Usuń konto na stałe');
      expect(confirm.disabled).toBe(true);
      type(page, 'jan@example.com');
      await settle();
      expect(confirm.disabled).toBe(true);
      type(page, ' Anna@Example.com ');
      page.querySelector<HTMLInputElement>('input[type="checkbox"]')!.click();
      await settle();
      expect(confirm.disabled).toBe(false);

      confirm.click();
      const operation = apollo.expectOne(DeleteAccountDocument);
      expect(operation.operation.variables).toEqual({ removeNames: true });
      operation.flushData({ deleteAccount: true });
      await settle();

      expect(session.forget).toHaveBeenCalled();
      expect(page.querySelector('h1')?.textContent).toBe('Konto usunięte');
      expect(page.textContent).not.toContain('anna@example.com');
    });

    it('keeps the names unless asked, and the account when the API refuses', async () => {
      const { page, settle } = await ask([], { email: null });
      button(page, 'Usuń konto na stałe').click();
      const operation = apollo.expectOne(DeleteAccountDocument);
      expect(operation.operation.variables).toEqual({ removeNames: false });
      operation.graphqlErrors([{ message: 'x', extensions: { code: 'OWNS_GROUP' } }]);
      await settle();

      expect(page.querySelector('[role="alert"]')?.textContent).toContain('Jesteś właścicielem');
      expect(session.forget).not.toHaveBeenCalled();
    });
  });
});
