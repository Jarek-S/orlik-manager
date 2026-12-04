/** Production build (angular.json replaces environment.ts with this file). */
export const environment = {
  authority: 'https://auth.orlik.net.pl/realms/orlik',
  /** Same domain as the app (Caddy routes /graphql to the backend). */
  apiUrl: '/graphql',
  /**
   * Turnstile site key of the widget orlik.net.pl (public, unlike the secret key, which is only in the server's
   * .env as TURNSTILE_SECRET_KEY).
   */
  turnstileSiteKey: '0x4AAAAAAGf-GGzl7aQeHl_y',
  /** Phase 1a goes live with the quick list only: no accounts yet (no sign-in button). */
  signInEnabled: false,
};
