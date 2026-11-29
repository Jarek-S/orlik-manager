package pl.net.orlik;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.common.protection.HumanCheck;

/** Tests do not call Cloudflare: the token {@value #PASS} passes the anti-bot check, any other fails. */
@TestConfiguration(proxyBeanMethods = false)
public class TestHumanCheck {

    public static final String PASS = "test-human";

    @Bean
    @Primary
    HumanCheck testHumanCheck() {
        return (token, address) -> {
            if (!PASS.equals(token)) {
                throw new DomainException(CommonErrorCode.HUMAN_CHECK_FAILED);
            }
        };
    }
}
