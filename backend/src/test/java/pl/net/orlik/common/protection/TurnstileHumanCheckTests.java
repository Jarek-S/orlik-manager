package pl.net.orlik.common.protection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;

/** The Turnstile client against a local stand-in for Cloudflare's siteverify endpoint. */
class TurnstileHumanCheckTests {

    private HttpServer cloudflare;
    private final AtomicReference<String> lastForm = new AtomicReference<>();
    private volatile String answer = "{\"success\":true,\"error-codes\":[],\"hostname\":\"orlik.net.pl\"}";
    private TurnstileHumanCheck check;

    @BeforeEach
    void start() throws IOException {
        cloudflare = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        cloudflare.createContext("/siteverify", exchange -> {
            lastForm.set(URLDecoder.decode(new String(exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8), StandardCharsets.UTF_8));
            byte[] body = answer.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        cloudflare.start();
        URI url = URI.create("http://127.0.0.1:" + cloudflare.getAddress().getPort() + "/siteverify");
        check = new TurnstileHumanCheck(new TurnstileProperties("secret-key", url));
    }

    @AfterEach
    void stop() {
        cloudflare.stop(0);
    }

    @Test
    void validTokenPassesAndSendsSecretTokenAndAddress() {
        assertThatCode(() -> check.verify("widget-token", "203.0.113.7")).doesNotThrowAnyException();

        assertThat(lastForm.get()).contains("secret=secret-key", "response=widget-token", "remoteip=203.0.113.7");
    }

    @Test
    void tokenCloudflareRejectsFails() {
        answer = "{\"success\":false,\"error-codes\":[\"invalid-input-response\"]}";

        assertFails(() -> check.verify("used-token", "203.0.113.7"));
    }

    @Test
    void missingTokenFailsWithoutAskingCloudflare() {
        assertFails(() -> check.verify(" ", "203.0.113.7"));
        assertThat(lastForm.get()).isNull();
    }

    @Test
    void unreachableCloudflareFailsClosed() {
        cloudflare.stop(0);

        assertFails(() -> check.verify("widget-token", "203.0.113.7"));
    }

    private static void assertFails(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThat(catchThrowableOfType(DomainException.class, call).code())
                .isEqualTo(CommonErrorCode.HUMAN_CHECK_FAILED);
    }
}
