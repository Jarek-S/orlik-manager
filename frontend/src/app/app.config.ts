import { provideHttpClient, withFetch, withInterceptors } from '@angular/common/http';
import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter } from '@angular/router';
import { provideSpartanHlm } from '@spartan-ng/helm/utils';
import { authInterceptor } from 'angular-auth-oidc-client';
import { routes } from './app.routes';
import { provideAuthentication } from './core/auth/auth.providers';
import { provideGraphQl } from './core/graphql/graphql.providers';
import { provideI18n } from './core/i18n/i18n.providers';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes),
    provideHttpClient(withFetch(), withInterceptors([authInterceptor()])),
    provideI18n(),
    provideAuthentication(),
    provideGraphQl(),
    provideSpartanHlm(),
  ],
};
