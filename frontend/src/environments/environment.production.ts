/** Production build (angular.json replaces environment.ts with this file). */
export const environment = {
  authority: 'https://auth.orlik.net.pl/realms/orlik',
  /** Same domain as the app (Caddy routes /graphql to the backend). */
  apiUrl: '/graphql',
};
