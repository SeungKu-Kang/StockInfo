package com.stockinfo.application;

import com.stockinfo.application.port.MarketDataSource;
import com.stockinfo.application.port.MarketEventRepository;
import com.stockinfo.application.port.NotificationSender;
import com.stockinfo.config.AppProperties;
import com.stockinfo.domain.MarketEvent;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * The application's heart: iterate every registered source, deduplicate against storage, persist new
 * events, and notify.
 *
 * <p>Three core guarantees:
 * <ul>
 *   <li><b>Isolation</b> — each source is wrapped in try/catch so one failing source never blocks
 *       the others.</li>
 *   <li><b>Dedup</b> — an event is new only if {@code (source, externalId)} is not already stored,
 *       so re-polling the same filing every 5 minutes does not re-notify.</li>
 *   <li><b>Baseline</b> — when {@code app.notify-on-first-run=false}, a source's very first poll is
 *       stored silently (no alert storm); only items appearing on later polls are pushed.</li>
 * </ul>
 */
@Service
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final List<MarketDataSource> sources;
    private final MarketEventRepository repository;
    private final NotificationSender notifier;
    private final boolean notifyOnFirstRun;

    public IngestionService(List<MarketDataSource> sources,
                            MarketEventRepository repository,
                            NotificationSender notifier,
                            AppProperties properties) {
        this.sources = sources;
        this.repository = repository;
        this.notifier = notifier;
        this.notifyOnFirstRun = properties.notifyOnFirstRun();
    }

    /** Polls all sources once. Safe to call repeatedly; intended to be driven by the scheduler. */
    public void pollAll() {
        if (sources.isEmpty()) {
            log.warn("No market data sources are enabled; nothing to poll.");
            return;
        }
        log.info("Polling {} source(s)...", sources.size());
        for (MarketDataSource source : sources) {
            try {
                process(source);
            } catch (Exception e) {
                // Isolation: log and move on so other sources still run.
                log.error("Source '{}' failed and was skipped this cycle: {}",
                        source.sourceName(), e.toString(), e);
            }
        }
    }

    private void process(MarketDataSource source) {
        String name = source.sourceName();
        List<MarketEvent> fetched = source.fetchLatest();

        boolean baseline = !notifyOnFirstRun && repository.countBySource(name) == 0;
        int newCount = 0;
        int notified = 0;

        for (MarketEvent event : fetched) {
            if (repository.exists(event.source(), event.externalId())) {
                continue;
            }
            // Save first so dedup integrity holds even if notification later fails.
            repository.save(event);
            newCount++;

            if (baseline) {
                continue;
            }
            try {
                notifier.send(event);
                notified++;
            } catch (Exception e) {
                log.warn("Notification failed for {} '{}' (stored, will not retry): {}",
                        name, event.externalId(), e.toString());
            }
        }

        log.info("Source '{}': fetched={} new={} notified={}{}",
                name, fetched.size(), newCount, notified, baseline ? " (baseline, silent)" : "");
    }
}
