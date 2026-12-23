import {
  EnvironmentProviders,
  inject,
  isDevMode,
  makeEnvironmentProviders,
  provideAppInitializer,
} from '@angular/core';
import { LogLevel, OidcSecurityService, provideAuth } from 'angular-auth-oidc-client';
import { catchError, type Observable, of } from 'rxjs';
import { environment } from '../../../environments/environment';

/**
 * Sign-in through Keycloak (realm orlik, public client orlik-web): authorization code flow with PKCE, tokens in
 * session storage, renewed with the refresh token. The access token goes only to the platform API (`secureRoutes`,
 * added by `authInterceptor`). On start-up the app finishes a returning sign-in (the code in the
 * URL) or restores the session before the first render.
 */
export function provideAuthentication(): EnvironmentProviders {
  return makeEnvironmentProviders([
    provideAuth({
      config: {
        authority: environment.authority,
        clientId: 'orlik-web',
        redirectUrl: window.location.origin,
        postLogoutRedirectUri: window.location.origin,
        scope: 'openid profile email',
        responseType: 'code',
        silentRenew: true,
        useRefreshToken: true,
        renewTimeBeforeTokenExpiresInSeconds: 30,
        secureRoutes: [environment.apiUrl],
        logLevel: isDevMode() ? LogLevel.Warn : LogLevel.None,
      },
    }),
    provideAppInitializer(finishSignIn),
  ]);
}

/**
 * A sign-in that cannot be finished must not stop the app from starting: the visitor is simply not signed in. The
 * usual case is a new account — the link from the e-mail opens in a new tab, which knows nothing about the sign-in
 * started in the first one.
 */
export function finishSignIn(): Observable<unknown> {
  return inject(OidcSecurityService)
    .checkAuthMultiple()
    .pipe(
      catchError((error: unknown) => {
        console.warn('Sign-in not finished', error);
        // The used code out of the address, or reloading the page would fail again
        history.replaceState(null, '', location.pathname);
        return of(null);
      }),
    );
}
