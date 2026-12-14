package com.joelfinance.scheduler;

import com.joelfinance.services.RecurrenceService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RecurringTransactionScheduler {
    private final RecurrenceService recurrenceService;

    public RecurringTransactionScheduler(RecurrenceService recurrenceService) {
        this.recurrenceService = recurrenceService;
    }

    @Scheduled(cron = "0 15 0 * * *")
    public void generateRecurringTransactions() {
        recurrenceService.recoverAll();
    }
}
