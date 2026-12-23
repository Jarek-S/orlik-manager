import { TestBed } from '@angular/core/testing';
import { OidcSecurityService } from 'angular-auth-oidc-client';
import { firstValueFrom, of, throwError } from 'rxjs';
import { finishSignIn } from './auth.providers';

describe('finishSignIn', () => {
  const checkAuthMultiple = vi.fn();

  beforeEach(() => {
    vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    history.replaceState(null, '', '/?code=abc&state=other-tab');
    TestBed.configureTestingModule({
      providers: [{ provide: OidcSecurityService, useValue: { checkAuthMultiple } }],
    });
  });

  afterEach(() => {
    vi.restoreAllMocks();
    history.replaceState(null, '', '/');
  });

  const run = () => firstValueFrom(TestBed.runInInjectionContext(finishSignIn));

  it('lets the app start when the sign-in was begun in another tab', async () => {
    checkAuthMultiple.mockReturnValue(throwError(() => new Error('no matching config')));

    expect(await run()).toBeNull();
    expect(location.search).toBe('');
  });

  it('leaves the address to the library when the check succeeds', async () => {
    checkAuthMultiple.mockReturnValue(of(['checked']));

    expect(await run()).toEqual(['checked']);
    expect(location.search).toContain('code=abc');
  });
});
