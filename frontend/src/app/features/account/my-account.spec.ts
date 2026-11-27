import { TestBed } from '@angular/core/testing';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { ApolloTestingController, ApolloTestingModule } from 'apollo-angular/testing';
import pl from '../../../../public/i18n/pl.json';
import { MeDocument, type MeQuery } from '../../core/graphql/generated';
import { MyAccount } from './my-account';

describe('MyAccount', () => {
  let apollo: ApolloTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [
        MyAccount,
        ApolloTestingModule,
        TranslocoTestingModule.forRoot({
          langs: { pl },
          translocoConfig: { availableLangs: ['pl'], defaultLang: 'pl' },
        }),
      ],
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
});
