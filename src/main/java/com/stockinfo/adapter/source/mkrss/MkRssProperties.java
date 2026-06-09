package com.stockinfo.adapter.source.mkrss;

import com.stockinfo.support.RetrySettings;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 매일경제 RSS settings ({@code app.sources.mk-rss}).
 *
 * <p>No API key required — all feeds are public RSS endpoints.
 *
 * @param enabled whether the MK RSS source is active.
 * @param retry   exponential-backoff retry settings.
 * @param feeds   RSS feed URLs to poll, each with a human label.
 */
@ConfigurationProperties(prefix = "app.sources.mk-rss")
public record MkRssProperties(
        boolean enabled,
        RetrySettings retry,
        List<Feed> feeds
) {

    public record Feed(String url, String label) {
    }

    public MkRssProperties {
        feeds = feeds == null ? List.of() : feeds;
        retry = retry == null ? RetrySettings.defaults() : retry;
    }
}
