package pl.net.orlik;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.boot.json.JsonParserFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * Mailpit (the dev mail catcher from docker-compose.yml) in a container, with just enough of its REST API to read
 * the e-mail a test expects. Started when created; stopped by Spring together with the context.
 */
public final class Mailpit implements AutoCloseable {

    public static final String NETWORK_ALIAS = "mailpit";
    public static final int SMTP_PORT = 1025;
    private static final int API_PORT = 8025;
    private static final Duration WAIT = Duration.ofSeconds(20);

    private final GenericContainer<?> container;
    private final HttpClient http = HttpClient.newHttpClient();

    @SuppressWarnings("resource")
    Mailpit(Network network) {
        container = new GenericContainer<>("axllent/mailpit:v1.34.0")
                .withNetwork(network)
                .withNetworkAliases(NETWORK_ALIAS)
                .withExposedPorts(API_PORT, SMTP_PORT)
                .waitingFor(Wait.forHttp("/livez").forPort(API_PORT));
        container.start();
    }

    /**
     * Waits for the newest e-mail to {@code recipient} and returns the first link in its text that matches
     * {@code linkPattern}.
     */
    public URI awaitLink(String recipient, Pattern linkPattern) {
        long deadline = System.nanoTime() + WAIT.toNanos();
        while (System.nanoTime() < deadline) {
            String text = newestText(recipient);
            if (text != null) {
                Matcher matcher = linkPattern.matcher(text);
                if (matcher.find()) {
                    return URI.create(matcher.group());
                }
                throw new IllegalStateException("No matching link in the e-mail to " + recipient + ":\n" + text);
            }
            pause();
        }
        throw new IllegalStateException("No e-mail to " + recipient + " within " + WAIT);
    }

    /** Deletes every e-mail, for a test that awaits a second one to the same address. */
    public void clear() {
        send(HttpRequest.newBuilder(uri("/api/v1/messages")).DELETE().build());
    }

    private String newestText(String recipient) {
        Map<String, Object> found = get("/api/v1/search?query=" + encode("to:\"" + recipient + "\""));
        List<?> messages = (List<?>) found.get("messages");
        if (messages == null || messages.isEmpty()) {
            return null;
        }
        String id = (String) ((Map<?, ?>) messages.getFirst()).get("ID");
        return (String) get("/api/v1/message/" + id).get("Text");
    }

    private Map<String, Object> get(String path) {
        return JsonParserFactory.getJsonParser().parseMap(send(HttpRequest.newBuilder(uri(path)).build()));
    }

    private URI uri(String path) {
        return URI.create("http://" + container.getHost() + ":" + container.getMappedPort(API_PORT) + path);
    }

    private String send(HttpRequest request) {
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("Mailpit " + request.uri().getPath() + ": " + response.statusCode()
                        + " " + response.body());
            }
            return response.body();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static void pause() {
        try {
            Thread.sleep(200);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void close() {
        container.stop();
    }
}
