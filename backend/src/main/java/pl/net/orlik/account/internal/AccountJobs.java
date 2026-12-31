package pl.net.orlik.account.internal;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Finishes what deleting an account could not, on one backend instance at a time (ShedLock). */
@Component
public class AccountJobs {

    private final AccountDeletion deletion;

    AccountJobs(AccountDeletion deletion) {
        this.deletion = deletion;
    }

    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT1M")
    @SchedulerLock(name = "account-jobs")
    public void run() {
        deletion.removeRemainingIdentities();
    }
}
