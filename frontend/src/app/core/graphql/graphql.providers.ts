import { inject, Provider } from '@angular/core';
import { InMemoryCache } from '@apollo/client';
import { provideApollo } from 'apollo-angular';
import { HttpLink } from 'apollo-angular/http';
import { environment } from '../../../environments/environment';

/**
 * Apollo over Angular's HttpClient, so the auth interceptor adds the access token. Operations are typed documents
 * generated from the backend schema (`*.generated.ts`, `npm run codegen`).
 */
export function provideGraphQl(): Provider {
  return provideApollo(() => ({
    link: inject(HttpLink).create({ uri: environment.apiUrl }),
    cache: new InMemoryCache(),
  }));
}
