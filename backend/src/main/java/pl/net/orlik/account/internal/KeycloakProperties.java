package pl.net.orlik.account.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code orlik.keycloak}: the backend's own access to Keycloak, for deleting users.
 *
 * @param url          Keycloak as the backend reaches it (in production inside the Docker network, as the admin API
 *                     is not public)
 * @param clientSecret of the client with the right to manage users; empty where there is no Keycloak
 */
@ConfigurationProperties("orlik.keycloak")
record KeycloakProperties(String url, String realm, String clientId, String clientSecret) {

    /** Without the secret, unlike a record's default. */
    @Override
    public String toString() {
        return "KeycloakProperties[url=%s, realm=%s, clientId=%s]".formatted(url, realm, clientId);
    }
}
