/** Development: Keycloak from docker compose (see CLAUDE.md). */
export const environment = {
  authority: 'http://localhost:8080/realms/orlik',
  /**
   * Through ng serve's proxy (proxy.conf.json) to the backend on :8081 — same origin as in production, so the
   * quick list's cookie and the missing CORS behave the same.
   */
  apiUrl: '/graphql',
  /** Cloudflare's public test key: the widget always passes (the backend's test secret accepts it). */
  turnstileSiteKey: '1x00000000000000000000AA',
  /** Development: signing in with the local Keycloak. */
  signInEnabled: true,
};
