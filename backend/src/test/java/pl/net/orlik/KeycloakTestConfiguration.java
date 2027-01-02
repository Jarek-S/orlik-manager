package pl.net.orlik;

import dasniko.testcontainers.keycloak.KeycloakContainer;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.Network;
import org.testcontainers.utility.MountableFile;

/**
 * A real Keycloak (the image from docker-compose.yml) with realm {@code orlik} imported from
 * {@code docker/keycloak/import} — the same files as in development, including the test users anna and jan.
 * The backend's {@code issuer-uri} points to it instead of {@link TestIssuer}. Keycloak sends its e-mail to
 * Mailpit (image from docker-compose.yml) on a shared Docker network, as in development.
 */
@TestConfiguration(proxyBeanMethods = false)
public class KeycloakTestConfiguration {

    public static final String WEB_URL = "http://localhost:4200";
    private static final String BACKEND_SECRET = "backend-test-secret";
    private static final Path IMPORT = Path.of("../docker/keycloak/import");
    /** The look of the sign-in pages (the realm's {@code loginTheme}); its templates are ours to break. */
    private static final Path THEME = Path.of("../docker/keycloak/themes/orlik");

    @Bean(destroyMethod = "close")
    Network keycloakNetwork() {
        return Network.newNetwork();
    }

    @Bean
    Mailpit mailpit(Network keycloakNetwork) {
        return new Mailpit(keycloakNetwork);
    }

    @Bean
    KeycloakContainer keycloakContainer(Network keycloakNetwork, Mailpit mailpit) {
        KeycloakContainer keycloak = new KeycloakContainer("quay.io/keycloak/keycloak:26.8.4-2")
                .withNetwork(keycloakNetwork)
                // Placeholders in the realm file (docker-compose.yml passes them the same way)
                .withEnv("ORLIK_WEB_URL", WEB_URL)
                .withEnv("ORLIK_BACKEND_CLIENT_SECRET", BACKEND_SECRET)
                .withEnv("SMTP_HOST", Mailpit.NETWORK_ALIAS)
                .withEnv("SMTP_PORT", String.valueOf(Mailpit.SMTP_PORT));
        // Files in /opt/keycloak/data/import are imported on start (the container always runs --import-realm)
        for (String file : new String[] {"orlik-realm.json", "orlik-users-0.json"}) {
            Path source = IMPORT.resolve(file);
            if (!Files.isRegularFile(source)) {
                throw new IllegalStateException("Realm file not found: " + source.toAbsolutePath()
                        + " (run the tests from backend/)");
            }
            keycloak.withCopyFileToContainer(MountableFile.forHostPath(source), "/opt/keycloak/data/import/" + file);
        }
        return keycloak.withCopyFileToContainer(MountableFile.forHostPath(THEME), "/opt/keycloak/themes/orlik");
    }

    @Bean
    DynamicPropertyRegistrar keycloakIssuer(KeycloakContainer keycloak) {
        return registry -> {
            registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> realmUrl(keycloak));
            registry.add("orlik.keycloak.url", keycloak::getAuthServerUrl);
            registry.add("orlik.keycloak.client-secret", () -> BACKEND_SECRET);
        };
    }

    public static String realmUrl(KeycloakContainer keycloak) {
        return keycloak.getAuthServerUrl() + "/realms/orlik";
    }
}
