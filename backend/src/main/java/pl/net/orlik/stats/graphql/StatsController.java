package pl.net.orlik.stats.graphql;

import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import pl.net.orlik.account.CurrentAccount;
import pl.net.orlik.stats.internal.Scorers;
import pl.net.orlik.stats.internal.ScorersTable;

/** {@code stats.graphqls}. */
@Controller
class StatsController {

    private final Scorers scorers;

    StatsController(Scorers scorers) {
        this.scorers = scorers;
    }

    @QueryMapping
    ScorersTable groupScorers(@Argument UUID groupId, @AuthenticationPrincipal CurrentAccount account) {
        return scorers.inGroup(groupId, account);
    }
}
