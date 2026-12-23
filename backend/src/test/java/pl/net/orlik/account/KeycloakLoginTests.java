package pl.net.orlik.account;

import static org.assertj.core.api.Assertions.assertThat;

import dasniko.testcontainers.keycloak.KeycloakContainer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.tester.AutoConfigureHttpGraphQlTester;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.graphql.test.tester.HttpGraphQlTester;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import pl.net.orlik.KeycloakLogin;
import pl.net.orlik.KeycloakTestConfiguration;
import pl.net.orlik.TestcontainersConfiguration;

/**
 * The realm from the repository and the backend fit together: a user signed in through Keycloak like the frontend
 * does (client orlik-web, PKCE) gets their account; a token of another client of the same realm is rejected.
 * Its own Spring context (issuer = the Keycloak container), so it starts its own containers.
 */
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureHttpGraphQlTester
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, KeycloakTestConfiguration.class})
class KeycloakLoginTests {

    @Autowired
    KeycloakContainer keycloak;

    @Autowired
    HttpGraphQlTester graphQl;

    @Autowired
    MockMvcTester mvc;

    private KeycloakLogin login;

    @BeforeEach
    void setUp() {
        login = new KeycloakLogin(KeycloakTestConfiguration.realmUrl(keycloak));
    }

    @Test
    void userSignedInThroughTheWebClientGetsTheirAccount() {
        String token = login.accessToken("orlik-web", KeycloakTestConfiguration.WEB_URL + "/", "anna@example.com", "anna-orlik-dev");

        graphQl.mutate().header(HttpHeaders.AUTHORIZATION, "Bearer " + token).build()
                .documentName("me").execute()
                .path("me.email").entity(String.class).isEqualTo("anna@example.com")
                .path("me.emailVerified").entity(Boolean.class).isEqualTo(true)
                .path("me.operator").entity(Boolean.class).isEqualTo(false)
                .path("me.id").hasValue();
    }

    @Test
    void tokenOfAnotherClientOfTheRealmIsRejected() {
        // Keycloak's built-in account console: a real token of the same realm and user, but not for orlik-api
        String token = login.accessToken("account-console",
                KeycloakTestConfiguration.realmUrl(keycloak) + "/account/", "jan@example.com", "jan-orlik-dev");

        assertThat(mvc.post().uri("/graphql")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("""
                        {"query":"{ me { id } }"}"""))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }
}
