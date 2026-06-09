package com.stockinfo.adapter.source.newsapi;

import com.stockinfo.support.RetrySettings;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * NewsAPI settings ({@code app.sources.newsapi}).
 *
 * @param enabled  whether the NewsAPI source is active.
 * @param apiKey   free key from <a href="https://newsapi.org">newsapi.org</a>. Inject via the
 *                 {@code NEWSAPI_KEY} environment variable. If blank the source is silently skipped.
 * @param pageSize maximum articles to return per keyword per poll (NewsAPI max: 100).
 * @param retry    exponential-backoff retry settings for NewsAPI calls.
 * @param keywords search queries issued against {@code /v2/everything}.
 */
@ConfigurationProperties(prefix = "app.sources.newsapi")
public record NewsApiProperties(
        boolean enabled,
        String apiKey,
        int pageSize,
        RetrySettings retry,
        List<String> keywords
) {

    public NewsApiProperties {
        keywords = keywords == null ? List.of() : keywords;
        retry = retry == null ? RetrySettings.defaults() : retry;
        if (pageSize <= 0) {
            pageSize = 10;
        }
    }
}
