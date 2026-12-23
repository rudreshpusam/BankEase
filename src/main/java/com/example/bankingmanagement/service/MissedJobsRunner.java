package com.example.bankingmanagement.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Runs batch jobs that were missed while the app was off (checked on start-up) or while the computer
 * was asleep (checked every hour). Turn off with app.batch.catch-up=false.
 */
@Component
@ConditionalOnProperty(name = "app.batch.catch-up", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class MissedJobsRunner {

    private final BankingSchedulerService schedulerService;

    @EventListener(ApplicationReadyEvent.class)
    public void onStartUp() {
        check();
    }

    @Scheduled(cron = "0 15 * * * *")
    public void hourly() {
        check();
    }

    private void check() {
        try {
            schedulerService.runMissedJobs(LocalDateTime.now());
        } catch (RuntimeException ex) {
            // A failed catch-up must not stop the app; the next check tries again.
            log.error("Could not run the missed batch jobs", ex);
        }
    }
}
