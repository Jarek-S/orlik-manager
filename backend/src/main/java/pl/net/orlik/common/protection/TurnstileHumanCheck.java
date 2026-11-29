package pl.net.orlik.common.protection;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;

/** {@link HumanCheck} with Cloudflare Turnstile's siteverify API. */
@Component
@EnableConfigurationProperties(TurnstileProperties.class)
class TurnstileHumanCheck implements HumanCheck {

    private static final Logger log = LoggerFactory.getLogger(TurnstileHumanCheck.class);
    /** Turnstile tokens are at most 2048 characters. */
    private static final int MAX_TOKEN_LENGTH = 2048;

    private final TurnstileProperties properties;
    private final RestClient client;

    TurnstileHumanCheck(TurnstileProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(Duration.ofSeconds(3));
        requests.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder().requestFactory(requests).build();
    }

    @Override
    public void verify(String token, String address) {
        if (token == null || token.isBlank() || token.length() > MAX_TOKEN_LENGTH) {
            throw new DomainException(CommonErrorCode.HUMAN_CHECK_FAILED);
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("secret", properties.secretKey());
        form.add("response", token);
        form.add("remoteip", address);
        SiteVerifyResponse response;
        try {
            response = client.post().uri(properties.verifyUrl())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(SiteVerifyResponse.class);
        } catch (RestClientException unavailable) {
            // Fail closed: without the check a bot could flood the lists while Cloudflare is unreachable
            log.warn("Turnstile verification failed: {}", unavailable.getMessage());
            throw new DomainException(CommonErrorCode.HUMAN_CHECK_FAILED);
        }
        if (response == null || !response.success()) {
            throw new DomainException(CommonErrorCode.HUMAN_CHECK_FAILED);
        }
    }

    record SiteVerifyResponse(boolean success) {
    }
}
