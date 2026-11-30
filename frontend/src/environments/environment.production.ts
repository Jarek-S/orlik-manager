/** Production build (angular.json replaces environment.ts with this file). */
export const environment = {
  authority: 'https://auth.orlik.net.pl/realms/orlik',
  /** Same domain as the app (Caddy routes /graphql to the backend). */
  apiUrl: '/graphql',
  /**
   * Turnstile site key (public, unlike the secret key in the backend's .env). Until the Cloudflare account exists:
   * the test key — replace before the first deployment.
   */
  turnstileSiteKey: '1x00000000000000000000AA',
  /** Phase 1a goes live with the quick list only: no accounts yet (no sign-in button). */
  signInEnabled: false,
};
