import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { ApolloTestingController, ApolloTestingModule } from 'apollo-angular/testing';
import pl from '../../../../public/i18n/pl.json';
import { Session } from '../../core/auth/session';
import {
  AcceptInvitationDocument,
  InvitationDocument,
  type InvitationQuery,
} from '../../core/graphql/generated';
import { InvitationPage } from './invitation-page';

const GROUP_ID = '0193a0b4-7c3e-7d2a-9f1e-3b5c6d7e8f90';

describe('InvitationPage', () => {
  let apollo: ApolloTestingController;
  let navigate: ReturnType<typeof vi.spyOn>;
  const session = {
    signedIn: signal(false),
    displayName: signal('jan@example.com'),
    signIn: vi.fn(),
  };

  beforeEach(() => {
    session.signedIn.set(true);
    session.signIn.mockClear();
    TestBed.configureTestingModule({
      imports: [
        ApolloTestingModule,
        TranslocoTestingModule.forRoot({
          langs: { pl },
          translocoConfig: { availableLangs: ['pl'], defaultLang: 'pl' },
        }),
      ],
      providers: [provideRouter([]), { provide: Session, useValue: session }],
    });
    apollo = TestBed.inject(ApolloTestingController);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  });

  afterEach(() => apollo.verify());

  async function render(preview: Partial<InvitationQuery['invitation']> | string) {
    const fixture = TestBed.createComponent(InvitationPage);
    fixture.componentRef.setInput('token', 'secret');
    fixture.detectChanges();
    const operation = apollo.expectOne(InvitationDocument);
    expect(operation.operation.variables).toEqual({ token: 'secret' });
    if (typeof preview === 'string') {
      operation.graphqlErrors([{ message: 'x', extensions: { code: preview } }]);
    } else {
      operation.flushData({
        invitation: { groupName: 'Czwartkowa', playerName: null, myGroupId: null, ...preview },
      });
    }
    const settle = async () => {
      await fixture.whenStable();
      fixture.detectChanges();
    };
    await settle();
    return { page: fixture.nativeElement as HTMLElement, settle };
  }

  it('shows a visitor the group and asks them to sign in', async () => {
    session.signedIn.set(false);
    const { page } = await render({});

    expect(page.querySelector('h1')?.textContent).toContain('Czwartkowa');
    expect(page.querySelector('form')).toBeNull();
    page.querySelector('button')!.click();
    expect(session.signIn).toHaveBeenCalled();
  });

  it('lets the invited person correct the name and join', async () => {
    const { page, settle } = await render({ playerName: 'Wojtek' });
    const field = page.querySelector('input')!;
    expect(field.value).toBe('Wojtek');
    expect(page.textContent).toContain('jan@example.com');

    field.value = 'Wojtas ';
    field.dispatchEvent(new Event('input'));
    page.querySelector<HTMLButtonElement>('button[type="submit"]')!.click();
    const operation = apollo.expectOne(AcceptInvitationDocument);
    expect(operation.operation.variables).toEqual({ token: 'secret', displayName: 'Wojtas' });
    operation.flushData({ acceptInvitation: GROUP_ID });
    await settle();

    expect(navigate).toHaveBeenCalledWith(['/groups', GROUP_ID], { replaceUrl: true });
  });

  it('sends nothing without a name', async () => {
    const { page, settle } = await render({ playerName: 'Wojtek' });
    const field = page.querySelector('input')!;
    field.value = '';
    field.dispatchEvent(new Event('input'));
    page.querySelector<HTMLButtonElement>('button[type="submit"]')!.click();
    await settle();

    apollo.expectNone(AcceptInvitationDocument);
    expect(field.getAttribute('aria-invalid')).toBe('true');
  });

  it('takes a member straight to the group', async () => {
    const { page } = await render({ playerName: 'Wojtek', myGroupId: GROUP_ID });

    expect(navigate).toHaveBeenCalledWith(['/groups', GROUP_ID], { replaceUrl: true });
    expect(page.querySelector('form')).toBeNull();
  });

  it('tells to ask for a new link when this one does not work', async () => {
    const { page } = await render('INVITATION_INVALID');

    expect(page.querySelector('[role="alert"]')?.textContent).toContain('Poproś o nowy link');
  });

  it('shows why joining failed', async () => {
    const { page, settle } = await render({ playerName: 'Wojtek' });
    page.querySelector<HTMLButtonElement>('button[type="submit"]')!.click();
    apollo
      .expectOne(AcceptInvitationDocument)
      .graphqlErrors([{ message: 'x', extensions: { code: 'INVITATION_INVALID' } }]);
    await settle();

    expect(page.querySelector('[role="alert"]')?.textContent).toContain('Poproś o nowy link');
    expect(navigate).not.toHaveBeenCalled();
  });
});
