package pl.net.orlik.account;

import dasniko.testcontainers.keycloak.KeycloakContainer;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.tester.AutoConfigureHttpGraphQlTester;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.graphql.test.tester.HttpGraphQlTester;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import pl.net.orlik.KeycloakLogin;
import pl.net.orlik.KeycloakLogin.Registration;
import pl.net.orlik.KeycloakTestConfiguration;
import pl.net.orlik.Mailpit;
import pl.net.orlik.TestcontainersConfiguration;

/**
 * Registration with e-mail and password in the repository realm: Keycloak sends the verification e-mail (caught by
 * Mailpit), the user opens the link and only then signs in — with a verified address, which the backend trusts.
 * Same Spring context as {@link KeycloakLoginTests}, so the containers are shared.
 */
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureHttpGraphQlTester
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, KeycloakTestConfiguration.class})
class KeycloakRegistrationTests {

    private static final Pattern VERIFICATION_LINK = Pattern.compile("https?://\\S+/login-actions/action-token\\?\\S+");

    @Autowired
    KeycloakContainer keycloak;

    @Autowired
    Mailpit mailpit;

    @Autowired
    HttpGraphQlTester graphQl;

    @Test
    void userRegisteredWithEmailAndPasswordVerifiesTheAddressAndGetsTheirAccount() {
        KeycloakLogin login = new KeycloakLogin(KeycloakTestConfiguration.realmUrl(keycloak));

        String token = login.registerAndVerify("orlik-web", KeycloakTestConfiguration.WEB_URL + "/",
                new Registration("ola@example.com", "Ola", "Nowak", "long-enough-password"),
                email -> mailpit.awaitLink(email, VERIFICATION_LINK));

        graphQl.mutate().header(HttpHeaders.AUTHORIZATION, "Bearer " + token).build()
                .documentName("me").execute()
                .path("me.email").entity(String.class).isEqualTo("ola@example.com")
                .path("me.emailVerified").entity(Boolean.class).isEqualTo(true)
                .path("me.id").hasValue();
    }
}
