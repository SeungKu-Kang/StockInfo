package com.stockinfo.application;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Drives {@link IngestionService#pollAll()} on a fixed delay. Interval and initial delay come from
 * {@code app.polling.*} in configuration (default 5 minutes).
 *
 * <p>{@code fixedDelay} (not {@code fixedRate}) means the next cycle starts only after the previous
 * one finishes, so a slow poll never overlaps itself.
 */
@Component
public class PollingScheduler {

    private final IngestionService ingestionService;

    public PollingScheduler(IngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    @Scheduled(
            fixedDelayString = "${app.polling.interval-ms}",
            initialDelayString = "${app.polling.initial-delay-ms}")
    public void poll() {
        ingestionService.pollAll();
    }
}
