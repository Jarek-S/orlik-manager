import { EnvironmentProviders, isDevMode } from '@angular/core';
import { LogLevel, provideAuth, withAppInitializerAuthCheck } from 'angular-auth-oidc-client';
import { environment } from '../../../environments/environment';

/**
 * Sign-in through Keycloak (realm orlik, public client orlik-web): authorization code flow with PKCE, tokens in
 * session storage, renewed with the refresh token. The access token goes only to the platform API (`secureRoutes`,
 * added by `authInterceptor`). On start-up the app finishes a returning sign-in (the code in the
 * URL) or restores the session before the first render.
 */
export function provideAuthentication(): EnvironmentProviders {
  return provideAuth(
    {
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
    },
    withAppInitializerAuthCheck(),
  );
}
