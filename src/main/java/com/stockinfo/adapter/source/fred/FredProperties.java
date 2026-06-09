package com.stockinfo.adapter.source.fred;

import com.stockinfo.support.RetrySettings;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * FRED settings ({@code app.sources.fred}).
 *
 * @param enabled              whether the FRED source is active.
 * @param apiKey               REQUIRED FRED API key (free from the St. Louis Fed). Inject via the
 *                             {@code FRED_API_KEY} environment variable.
 * @param observationsPerSeries how many most-recent observations to pull per series each poll.
 * @param retry                exponential-backoff retry settings for FRED calls.
 * @param series               watched series, each with a FRED series id and a human label.
 */
@ConfigurationProperties(prefix = "app.sources.fred")
public record FredProperties(
        boolean enabled,
        String apiKey,
        int observationsPerSeries,
        RetrySettings retry,
        List<Series> series
) {

    public record Series(String id, String label) {
    }

    public FredProperties {
        series = series == null ? List.of() : series;
        retry = retry == null ? RetrySettings.defaults() : retry;
        if (observationsPerSeries <= 0) {
            observationsPerSeries = 5;
        }
    }
}
