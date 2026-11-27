package pl.net.orlik;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.boot.json.JsonParserFactory;

/**
 * Signs a user in the way a browser application does: authorization code flow with PKCE (S256) through
 * Keycloak's login form, then exchanges the code for tokens. No shortcuts such as direct access grants, which the
 * realm's public clients do not allow. Also registers a new user the same way.
 */
public final class KeycloakLogin {

    private final String realmUrl;

    public KeycloakLogin(String realmUrl) {
        this.realmUrl = realmUrl;
    }

    /** @return the access token of {@code username}, issued to {@code clientId} */
    public String accessToken(String clientId, String redirectUri, String username, String password) {
        Browser browser = new Browser();
        String verifier = randomUrlSafe(32);
        HttpResponse<String> loginPage = browser.get(URI.create(realmUrl + "/protocol/openid-connect/auth?"
                + authorizationParameters(clientId, redirectUri, verifier)));
        HttpResponse<String> afterLogin = browser.post(formAction(loginPage, "kc-form-login"),
                Map.of("username", username, "password", password, "credentialId", ""));
        return exchange(clientId, redirectUri, verifier, codeFromRedirect(afterLogin, redirectUri));
    }

    /**
     * Registers a new user the way Keycloak 26.8 asks for it: the registration form (e-mail and name, no password),
     * the link from the verification e-mail (opened in the same browser session, as a user would), then the new
     * password. Returns the access token.
     *
     * @param verificationLink returns the link from the verification e-mail sent to the given address
     */
    public String registerAndVerify(String clientId, String redirectUri, Registration registration,
                                    Function<String, URI> verificationLink) {
        Browser browser = new Browser();
        String verifier = randomUrlSafe(32);
        HttpResponse<String> registrationPage = browser.get(URI.create(realmUrl
                + "/protocol/openid-connect/registrations?" + authorizationParameters(clientId, redirectUri, verifier)));
        HttpResponse<String> afterRegistration = browser.post(formAction(registrationPage, "kc-register-form"),
                Map.of("email", registration.email(),
                        "firstName", registration.firstName(),
                        "lastName", registration.lastName()));
        // Expected: Keycloak's "verify your e-mail" page (required action), which sends the e-mail - not the app
        HttpResponse<String> verifyEmailPage = followWithinKeycloak(browser, afterRegistration, redirectUri);
        if (verifyEmailPage.statusCode() != 200) {
            throw new IllegalStateException("Registration failed: " + verifyEmailPage.statusCode() + " "
                    + verifyEmailPage.body());
        }
        HttpResponse<String> afterVerification = browser.get(verificationLink.apply(registration.email()));
        HttpResponse<String> passwordPage = followWithinKeycloak(browser, afterVerification, redirectUri);
        HttpResponse<String> afterPassword = browser.post(formAction(passwordPage, "kc-passwd-update-form"),
                Map.of("password-new", registration.password(), "password-confirm", registration.password()));
        return exchange(clientId, redirectUri, verifier, codeFromRedirect(afterPassword, redirectUri));
    }

    private static HttpResponse<String> followWithinKeycloak(Browser browser, HttpResponse<String> response,
                                                             String redirectUri) {
        HttpResponse<String> current = response;
        for (int redirects = 0; current.statusCode() == 302 && redirects < 5; redirects++) {
            String location = current.headers().firstValue("Location").orElseThrow();
            if (location.startsWith(redirectUri)) {
                throw new IllegalStateException("Back in the application too early (a step was skipped): " + location);
            }
            current = browser.get(URI.create(location));
        }
        return current;
    }

    /** What a user types into Keycloak's registration form. */
    public record Registration(String email, String firstName, String lastName, String password) {
    }

    private static String authorizationParameters(String clientId, String redirectUri, String verifier) {
        return form(Map.of(
                "client_id", clientId,
                "redirect_uri", redirectUri,
                "response_type", "code",
                "scope", "openid",
                "state", randomUrlSafe(16),
                "code_challenge", challenge(verifier),
                "code_challenge_method", "S256"));
    }

    private String exchange(String clientId, String redirectUri, String verifier, String code) {
        HttpResponse<String> tokens = new Browser().post(URI.create(realmUrl + "/protocol/openid-connect/token"),
                Map.of("grant_type", "authorization_code",
                        "client_id", clientId,
                        "redirect_uri", redirectUri,
                        "code", code,
                        "code_verifier", verifier));
        if (tokens.statusCode() != 200) {
            throw new IllegalStateException("Token exchange failed: " + tokens.statusCode() + " " + tokens.body());
        }
        return (String) JsonParserFactory.getJsonParser().parseMap(tokens.body()).get("access_token");
    }

    /** One browser session: no automatic redirects, cookies kept between requests. */
    private static final class Browser {

        private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
        private final Map<String, String> cookies = new LinkedHashMap<>();

        HttpResponse<String> get(URI uri) {
            return send(HttpRequest.newBuilder(uri).GET());
        }

        HttpResponse<String> post(URI uri, Map<String, String> fields) {
            return send(HttpRequest.newBuilder(uri)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form(fields))));
        }

        private HttpResponse<String> send(HttpRequest.Builder request) {
            if (!cookies.isEmpty()) {
                request.header("Cookie", cookieHeader(cookies));
            }
            try {
                HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
                remember(cookies, response);
                return response;
            } catch (IOException e) {
                throw new IllegalStateException(e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
    }

    /**
     * Keycloak's login cookies are {@code Secure}; a browser sends them to {@code http://localhost} (a secure
     * context), the JDK's {@code CookieManager} does not — hence this minimal cookie jar.
     */
    private static void remember(Map<String, String> cookies, HttpResponse<?> response) {
        for (String header : response.headers().allValues("Set-Cookie")) {
            String[] nameValue = header.split(";", 2)[0].split("=", 2);
            cookies.put(nameValue[0].strip(), nameValue.length > 1 ? nameValue[1] : "");
        }
    }

    private static String cookieHeader(Map<String, String> cookies) {
        return cookies.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).collect(Collectors.joining("; "));
    }

    private static URI formAction(HttpResponse<String> page, String formId) {
        if (page.statusCode() != 200) {
            throw new IllegalStateException("No page with form " + formId + ": " + page.statusCode() + " " + page.body());
        }
        for (Pattern pattern : List.of(
                Pattern.compile("<form[^>]*id=\"" + formId + "\"[^>]*action=\"([^\"]+)\""),
                Pattern.compile("<form[^>]*action=\"([^\"]+)\"[^>]*id=\"" + formId + "\""))) {
            Matcher matcher = pattern.matcher(page.body());
            if (matcher.find()) {
                return URI.create(matcher.group(1).replace("&amp;", "&"));
            }
        }
        throw new IllegalStateException("No form " + formId + " on the page:\n" + page.body());
    }

    private static String codeFromRedirect(HttpResponse<String> response, String redirectUri) {
        String location = response.headers().firstValue("Location").orElseThrow(() ->
                new IllegalStateException("Login did not redirect (wrong password?): " + response.statusCode()));
        if (!location.startsWith(redirectUri)) {
            throw new IllegalStateException("Unexpected redirect: " + location);
        }
        Map<String, String> parameters = new LinkedHashMap<>();
        for (String pair : URI.create(location).getRawQuery().split("&")) {
            String[] keyValue = pair.split("=", 2);
            parameters.put(keyValue[0], keyValue.length > 1 ? URLDecoder.decode(keyValue[1], StandardCharsets.UTF_8) : "");
        }
        String code = parameters.get("code");
        if (code == null) {
            throw new IllegalStateException("No code in redirect: " + location);
        }
        return code;
    }

    private static String form(Map<String, String> values) {
        return values.entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                        + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }

    private static String randomUrlSafe(int bytes) {
        byte[] random = new byte[bytes];
        new SecureRandom().nextBytes(random);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(random);
    }

    private static String challenge(String verifier) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
