package com.stockinfo.support;

/**
 * Exponential-backoff retry parameters, bound from config and shared by source adapters.
 *
 * @param maxAttempts    total attempts including the first (e.g. 3 = 1 try + 2 retries).
 * @param initialDelayMs delay before the first retry.
 * @param multiplier     factor the delay is multiplied by after each failed attempt.
 */
public record RetrySettings(int maxAttempts, long initialDelayMs, double multiplier) {

    public static RetrySettings defaults() {
        return new RetrySettings(3, 500L, 2.0);
    }
}
