package dev.labs.nexwallet.scheduling.scheduler;

import dev.labs.nexwallet.scheduling.service.ProcessScheduledPaymentsService;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ScheduledPaymentRunner {

    private final ProcessScheduledPaymentsService processScheduledPaymentsService;

    @Scheduled(cron = "${app.scheduling.cron:0 0 8 * * *}")
    @SchedulerLock(name = "scheduled-payments")
    public void run() {
        processScheduledPaymentsService.processToday();
    }
}
