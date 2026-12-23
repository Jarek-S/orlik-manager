import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslocoService } from '@jsverse/transloco';
import { OidcSecurityService } from 'angular-auth-oidc-client';
import { of } from 'rxjs';
import { Session } from './session';

describe('Session', () => {
  const userData = signal<{ userData: unknown; allUserData: [] }>({
    userData: null,
    allUserData: [],
  });
  const oidc = {
    authenticated: signal({ isAuthenticated: true, allConfigsAuthenticated: [] }),
    userData,
    authorize: vi.fn(),
    logoffAndRevokeTokens: vi.fn(() => of(null)),
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        { provide: OidcSecurityService, useValue: oidc },
        { provide: TranslocoService, useValue: { getActiveLang: () => 'de' } },
      ],
    });
  });

  it('names the user by first name, otherwise by e-mail', () => {
    const session = TestBed.inject(Session);

    userData.set({ userData: { given_name: 'Anna', email: 'anna@example.com' }, allUserData: [] });
    expect(session.displayName()).toBe('Anna');
    expect(session.firstName()).toBe('Anna');
    userData.set({ userData: { email: 'ola@example.com' }, allUserData: [] });
    expect(session.displayName()).toBe('ola@example.com');
    expect(session.firstName()).toBeNull();
    userData.set({ userData: null, allUserData: [] });
    expect(session.displayName()).toBeNull();
  });

  it('opens the sign-in page in the language of the app', () => {
    TestBed.inject(Session).signIn();

    expect(oidc.authorize).toHaveBeenCalledWith(undefined, { customParams: { ui_locales: 'de' } });
  });

  it('signs out in Keycloak too', () => {
    TestBed.inject(Session).signOut();

    expect(oidc.logoffAndRevokeTokens).toHaveBeenCalled();
  });
});
