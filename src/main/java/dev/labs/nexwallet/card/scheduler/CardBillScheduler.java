package dev.labs.nexwallet.card.scheduler;

import dev.labs.nexwallet.card.service.CloseCardBillService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.YearMonth;

@Component
@RequiredArgsConstructor
public class CardBillScheduler {

    private static final Logger log = LoggerFactory.getLogger(CardBillScheduler.class);

    private final CloseCardBillService closeCardBillService;

    @Scheduled(cron = "${app.card.bill.close.cron:0 0 0 1 * *}")
    @SchedulerLock(name = "card-bill-close")
    public void closePreviousMonthBills() {
        YearMonth previous = YearMonth.now().minusMonths(1);
        log.info("Closing bills for {}/{}", previous.getMonthValue(), previous.getYear());
        closeCardBillService.closeBills(previous.getMonthValue(), previous.getYear());
    }
}
