package com.stockinfo.support;

import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Minimal exponential-backoff retry helper (no extra dependency). Retries on any
 * {@link RuntimeException}; re-throws the last exception once attempts are exhausted.
 */
public final class Retry {

    private static final Logger log = LoggerFactory.getLogger(Retry.class);

    private Retry() {
    }

    public static <T> T withBackoff(RetrySettings cfg, String description, Supplier<T> action) {
        int attempt = 0;
        long delayMs = cfg.initialDelayMs();
        while (true) {
            try {
                return action.get();
            } catch (RuntimeException e) {
                attempt++;
                if (attempt >= cfg.maxAttempts()) {
                    log.warn("[{}] failed after {} attempt(s): {}", description, attempt, e.toString());
                    throw e;
                }
                log.warn("[{}] attempt {}/{} failed ({}); retrying in {} ms",
                        description, attempt, cfg.maxAttempts(), e.toString(), delayMs);
                sleep(delayMs);
                delayMs = (long) (delayMs * cfg.multiplier());
            }
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted during retry backoff", ie);
        }
    }
}
