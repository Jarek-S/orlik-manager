package pl.net.orlik;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * A fake Keycloak realm for tests: OpenID discovery and the JWKS with the {@link TestTokens} key, on a free local
 * port (JDK HTTP server, started once per run). The backend's {@code issuer-uri} points here, so Spring Security
 * discovers the keys and validates tokens exactly as against the real Keycloak. Also the admin API's deleting of
 * users: it remembers whom, and can be switched off.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestIssuer {

    private static final String REALM_PATH = "/realms/orlik";
    private static final String JWKS_PATH = REALM_PATH + "/protocol/openid-connect/certs";
    private static final String USERS_PATH = "/admin/realms/orlik/users/";
    private static final Set<String> DELETED_USERS = ConcurrentHashMap.newKeySet();
    private static volatile boolean adminApiAvailable = true;
    private static final HttpServer SERVER = start();

    public static String issuerUri() {
        return "http://localhost:" + SERVER.getAddress().getPort() + REALM_PATH;
    }

    /** Whether the user ({@code sub}) has been deleted through the admin API. */
    public static boolean isUserDeleted(String sub) {
        return DELETED_USERS.contains(sub);
    }

    public static void setAdminApiAvailable(boolean available) {
        adminApiAvailable = available;
    }

    @Bean
    DynamicPropertyRegistrar issuerProperties() {
        return registry -> {
            registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", TestIssuer::issuerUri);
            registry.add("orlik.keycloak.url", () -> issuerUri().replace(REALM_PATH, ""));
            registry.add("orlik.keycloak.client-secret", () -> "test-secret");
        };
    }

    private static HttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext(REALM_PATH + "/.well-known/openid-configuration", exchange -> json(exchange, """
                    {"issuer":"%s","jwks_uri":"%s"}""".formatted(issuerUri(), issuerUri() + "/protocol/openid-connect/certs")));
            server.createContext(JWKS_PATH, exchange -> json(exchange, TestTokens.publicKeys().toString()));
            server.createContext(REALM_PATH + "/protocol/openid-connect/token", exchange -> json(exchange, """
                    {"access_token":"admin-token"}"""));
            server.createContext(USERS_PATH, TestIssuer::deleteUser);
            server.start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(0)));
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void deleteUser(HttpExchange exchange) throws IOException {
        int status;
        if (!adminApiAvailable) {
            status = 503;
        } else if (!"Bearer admin-token".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
            status = 401;
        } else {
            boolean newlyDeleted = DELETED_USERS.add(exchange.getRequestURI().getPath().substring(USERS_PATH.length()));
            status = newlyDeleted ? 204 : 404;
        }
        exchange.sendResponseHeaders(status, -1);
        exchange.close();
    }

    private static void json(HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
