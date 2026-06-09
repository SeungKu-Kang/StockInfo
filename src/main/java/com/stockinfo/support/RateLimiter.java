package com.stockinfo.support;

/**
 * Dead-simple token-free rate limiter that enforces a minimum interval between successive
 * {@link #acquire()} calls. Used to honor SEC EDGAR's request-rate guidance (max ~10 req/s).
 *
 * <p>Thread-safe via {@code synchronized}; one instance per source is sufficient.
 */
public final class RateLimiter {

    private final long minIntervalNanos;
    private long lastCallNanos = 0L;

    public RateLimiter(long minIntervalMs) {
        this.minIntervalNanos = Math.max(0L, minIntervalMs) * 1_000_000L;
    }

    /** Blocks if needed so that at least {@code minIntervalMs} elapses between calls. */
    public synchronized void acquire() {
        if (minIntervalNanos == 0L) {
            return;
        }
        long now = System.nanoTime();
        long earliestNext = lastCallNanos + minIntervalNanos;
        long waitNanos = earliestNext - now;
        if (waitNanos > 0) {
            try {
                Thread.sleep(waitNanos / 1_000_000L, (int) (waitNanos % 1_000_000L));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while rate limiting", e);
            }
            now = System.nanoTime();
        }
        lastCallNanos = now;
    }
}
