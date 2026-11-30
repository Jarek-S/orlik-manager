package pl.net.orlik.quicklist.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import pl.net.orlik.match.MatchSignups;

/**
 * The quick list's background job, every few minutes on one backend instance at a time (ShedLock): finish matches
 * that are over (a weekly list moves on), expire lists nobody uses, forget old traces of expired lists.
 */
@Component
public class QuickListJobs {

    private static final Logger log = LoggerFactory.getLogger(QuickListJobs.class);

    private final QuickListLifecycle lifecycle;
    private final MatchSignups matches;
    private final QuickListProperties properties;
    private final Clock clock;

    QuickListJobs(QuickListLifecycle lifecycle, MatchSignups matches, QuickListProperties properties, Clock clock) {
        this.lifecycle = lifecycle;
        this.matches = matches;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${orlik.quick-list.jobs-interval:PT5M}", initialDelayString = "PT1M")
    @SchedulerLock(name = "quick-list-jobs")
    public void run() {
        Instant now = Instant.now(clock);
        each(matches.quickListMatchesStartedBefore(now.minus(properties.moveOnAfter())), lifecycle::finishMatch);
        each(matches.quickListMatchesPlayedBefore(now.minus(properties.keepAfterLastMatch())),
                lifecycle::expireIfOver);
        lifecycle.forgetOldTraces();
    }

    /** One list's failure is logged and the others go on; the next run tries it again. */
    private static void each(Iterable<UUID> matchIds, Consumer<UUID> action) {
        for (UUID matchId : matchIds) {
            try {
                action.accept(matchId);
            } catch (RuntimeException e) {
                log.error("Quick list job failed for match {}", matchId, e);
            }
        }
    }
}
