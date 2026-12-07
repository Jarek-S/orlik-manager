package pl.net.orlik.match;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import pl.net.orlik.IntegrationTest;
import pl.net.orlik.common.BrowserId;
import pl.net.orlik.common.DomainException;
import pl.net.orlik.common.PlatformTime;
import pl.net.orlik.common.SecureTokens;

/** Many people press "sign up" at once: the row lock gives each place, and each name, to exactly one of them. */
@IntegrationTest
class ConcurrentSignUpTests {

    @Autowired
    MatchSignups matches;

    @Test
    void parallelSignUpsNeverOverfillTheList() throws Exception {
        UUID match = matches.createQuickListMatch(new MatchDetails(LocalDate.now(PlatformTime.ZONE).plusDays(2),
                LocalTime.of(19, 0), "Orlik", 5, null));
        int people = 12;
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < people; i++) {
                String name = "Gracz " + i;
                BrowserId browser = BrowserId.ofToken(SecureTokens.base64Url(32));
                results.add(pool.submit(() -> {
                    start.await();
                    return matches.signUp(match, name, browser);
                }));
            }
            start.countDown();
            for (Future<?> result : results) {
                result.get();
            }
        }

        MatchView view = matches.view(match, Optional.empty());
        assertThat(view.signups()).hasSize(people);
        assertThat(view.signups()).filteredOn(signup -> signup.status() == SignupStatus.CONFIRMED).hasSize(5);
        assertThat(view.signups()).filteredOn(signup -> signup.status() == SignupStatus.WAITLIST)
                .extracting(MatchView.SignupView::waitlistPosition)
                .containsExactly(1, 2, 3, 4, 5, 6, 7);
    }

    @Test
    void parallelSignUpsWithOneNameLeaveOneEntry() throws Exception {
        UUID match = matches.createQuickListMatch(new MatchDetails(LocalDate.now(PlatformTime.ZONE).plusDays(2),
                LocalTime.of(19, 0), "Orlik", 10, null));
        int people = 8;
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < people; i++) {
                // Players and the organizer, the name typed in different ways
                boolean organizer = i % 2 == 0;
                String name = i % 3 == 0 ? "Jan Kowalski" : " jan  KOWALSKI ";
                BrowserId browser = BrowserId.ofToken(SecureTokens.base64Url(32));
                results.add(pool.submit(() -> {
                    start.await();
                    return organizer ? matches.addByOrganizer(match, name, Optional.empty())
                            : matches.signUp(match, name, browser);
                }));
            }
            start.countDown();
            int refused = 0;
            for (Future<?> result : results) {
                try {
                    result.get();
                } catch (ExecutionException e) {
                    assertThat(e.getCause()).isInstanceOfSatisfying(DomainException.class,
                            refusal -> assertThat(refusal.code()).isEqualTo(MatchErrorCode.NAME_TAKEN));
                    refused++;
                }
            }
            assertThat(refused).isEqualTo(people - 1);
        }

        assertThat(matches.view(match, Optional.empty()).signups()).hasSize(1);
    }
}
