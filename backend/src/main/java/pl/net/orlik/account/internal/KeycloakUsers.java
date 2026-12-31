package pl.net.orlik.account.internal;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Duration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** Users in Keycloak, through its admin API; signs in as the backend's own client (client credentials). */
@Component
@EnableConfigurationProperties(KeycloakProperties.class)
class KeycloakUsers {

    private final KeycloakProperties properties;
    private final RestClient client;

    KeycloakUsers(KeycloakProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(Duration.ofSeconds(3));
        requests.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder().baseUrl(properties.url()).requestFactory(requests).build();
    }

    /**
     * Deletes the user with their sessions and links to Google or Facebook; one who is already gone is fine.
     *
     * @throws RuntimeException when Keycloak cannot be reached or refuses; safe to repeat
     */
    void delete(String sub) {
        if (properties.clientSecret() == null || properties.clientSecret().isBlank()) {
            throw new IllegalStateException("orlik.keycloak.client-secret is not set");
        }
        String token = accessToken();
        try {
            client.delete().uri("/admin/realms/{realm}/users/{id}", properties.realm(), sub)
                    .headers(headers -> headers.setBearerAuth(token))
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.NotFound alreadyGone) {
            // Deleted by an earlier attempt whose answer was lost, or in the admin console
        }
    }

    private String accessToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        TokenResponse response = client.post()
                .uri("/realms/{realm}/protocol/openid-connect/token", properties.realm())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(TokenResponse.class);
        if (response == null || response.accessToken() == null) {
            throw new IllegalStateException("Keycloak gave no access token");
        }
        return response.accessToken();
    }

    record TokenResponse(@JsonProperty("access_token") String accessToken) {
    }
}
