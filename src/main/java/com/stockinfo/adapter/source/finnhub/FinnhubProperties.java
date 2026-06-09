package com.stockinfo.adapter.source.finnhub;

import com.stockinfo.support.RetrySettings;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Finnhub settings ({@code app.sources.finnhub}).
 *
 * @param enabled     whether the Finnhub source is active.
 * @param apiKey      free key from <a href="https://finnhub.io">finnhub.io</a>. Inject via the
 *                    {@code FINNHUB_API_KEY} environment variable. If blank the source is silently skipped.
 * @param lookbackDays how many calendar days back the company-news window covers per poll.
 * @param retry       exponential-backoff retry settings.
 * @param symbols     ticker symbols to fetch company news for.
 */
@ConfigurationProperties(prefix = "app.sources.finnhub")
public record FinnhubProperties(
        boolean enabled,
        String apiKey,
        int lookbackDays,
        RetrySettings retry,
        List<String> symbols
) {

    public FinnhubProperties {
        symbols = symbols == null ? List.of() : symbols;
        retry = retry == null ? RetrySettings.defaults() : retry;
        if (lookbackDays <= 0) {
            lookbackDays = 7;
        }
    }
}
