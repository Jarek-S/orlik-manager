/** Development: Keycloak from docker compose (see CLAUDE.md). */
export const environment = {
  authority: 'http://localhost:8080/realms/orlik',
  /** Backend run with ./mvnw spring-boot:run (CORS allows http://localhost:4200). */
  apiUrl: 'http://localhost:8081/graphql',
};
