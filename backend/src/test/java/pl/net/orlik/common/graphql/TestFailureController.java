package pl.net.orlik.common.graphql;

import java.util.Map;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import pl.net.orlik.common.CommonErrorCode;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.common.ErrorCategory;
import pl.net.orlik.common.ErrorCode;

/** Test only ({@code graphql/test-errors.graphqls}): throws the exception a test asks for. */
@Controller
class TestFailureController {

    enum TestFailure { DOMAIN, DOMAIN_WITH_PARAMETERS, ACCESS_DENIED, CONCURRENT_MODIFICATION, UNEXPECTED }

    /** A module's own codes look like this. */
    enum TestErrorCode implements ErrorCode {
        TEAM_SIZE_EXCEEDED;

        @Override
        public ErrorCategory category() {
            return ErrorCategory.INVALID;
        }
    }

    @QueryMapping
    Boolean failWith(@Argument TestFailure failure) {
        throw switch (failure) {
            case DOMAIN -> new DomainException(CommonErrorCode.NOT_FOUND);
            case DOMAIN_WITH_PARAMETERS -> new DomainException(TestErrorCode.TEAM_SIZE_EXCEEDED, Map.of("max", 11));
            case ACCESS_DENIED -> new AccessDeniedException("not an admin of group 42");
            case CONCURRENT_MODIFICATION -> new OptimisticLockingFailureException("match 7 version 3");
            case UNEXPECTED -> new IllegalStateException("secret detail: connection string");
        };
    }
}
