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
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.boot.json.JsonParserFactory;

/**
 * Signs a user in the way a browser application does: authorization code flow with PKCE (S256) through
 * Keycloak's login form, then exchanges the code for tokens. No shortcuts such as direct access grants, which the
 * realm's public clients do not allow.
 */
public final class KeycloakLogin {

    private static final Pattern FORM_ACTION = Pattern.compile("<form[^>]*id=\"kc-form-login\"[^>]*action=\"([^\"]+)\"");
    private static final Pattern FORM_ACTION_ANY_ORDER =
            Pattern.compile("<form[^>]*action=\"([^\"]+)\"[^>]*id=\"kc-form-login\"");

    private final String realmUrl;

    public KeycloakLogin(String realmUrl) {
        this.realmUrl = realmUrl;
    }

    /** @return the access token of {@code username}, issued to {@code clientId} */
    public String accessToken(String clientId, String redirectUri, String username, String password) {
        try {
            HttpClient browser = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
            Map<String, String> cookies = new LinkedHashMap<>();
            String verifier = randomUrlSafe(32);
            String authorize = realmUrl + "/protocol/openid-connect/auth?" + form(Map.of(
                    "client_id", clientId,
                    "redirect_uri", redirectUri,
                    "response_type", "code",
                    "scope", "openid",
                    "state", randomUrlSafe(16),
                    "code_challenge", challenge(verifier),
                    "code_challenge_method", "S256"));
            HttpResponse<String> loginPage = browser.send(HttpRequest.newBuilder(URI.create(authorize)).build(),
                    HttpResponse.BodyHandlers.ofString());
            remember(cookies, loginPage);
            String action = loginFormAction(loginPage);

            HttpResponse<String> afterLogin = browser.send(HttpRequest.newBuilder(URI.create(action))
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .header("Cookie", cookieHeader(cookies))
                            .POST(HttpRequest.BodyPublishers.ofString(form(Map.of(
                                    "username", username, "password", password, "credentialId", ""))))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            String code = codeFromRedirect(afterLogin, redirectUri);

            HttpResponse<String> tokens = browser.send(HttpRequest.newBuilder(
                                    URI.create(realmUrl + "/protocol/openid-connect/token"))
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .POST(HttpRequest.BodyPublishers.ofString(form(Map.of(
                                    "grant_type", "authorization_code",
                                    "client_id", clientId,
                                    "redirect_uri", redirectUri,
                                    "code", code,
                                    "code_verifier", verifier))))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            if (tokens.statusCode() != 200) {
                throw new IllegalStateException("Token exchange failed: " + tokens.statusCode() + " " + tokens.body());
            }
            return (String) JsonParserFactory.getJsonParser().parseMap(tokens.body()).get("access_token");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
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

    private static String loginFormAction(HttpResponse<String> loginPage) {
        if (loginPage.statusCode() != 200) {
            throw new IllegalStateException("No login page: " + loginPage.statusCode() + " " + loginPage.body());
        }
        Matcher matcher = FORM_ACTION.matcher(loginPage.body());
        if (!matcher.find()) {
            matcher = FORM_ACTION_ANY_ORDER.matcher(loginPage.body());
            if (!matcher.find()) {
                throw new IllegalStateException("No login form on the page");
            }
        }
        return matcher.group(1).replace("&amp;", "&");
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
