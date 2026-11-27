/** Fails fast with a hint when the local stack from docker compose is not up (Keycloak is the last to start). */
export default async function globalSetup(): Promise<void> {
  const realm = 'http://localhost:8080/realms/orlik/.well-known/openid-configuration';
  try {
    const response = await fetch(realm);
    if (!response.ok) {
      throw new Error(`HTTP ${response.status}`);
    }
  } catch (error) {
    throw new Error(
      `Keycloak realm orlik is not reachable at ${realm} (${String(error)}). ` +
        'Start the local stack first: docker compose up -d (in the repository root).',
      { cause: error },
    );
  }
}
