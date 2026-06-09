package com.stockinfo.adapter.source.mkrss;

import com.stockinfo.support.RetrySettings;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 매일경제 RSS settings ({@code app.sources.mk-rss}).
 *
 * <p>No API key required — all feeds are public RSS endpoints.
 *
 * @param enabled  whether the MK RSS source is active.
 * @param retry    exponential-backoff retry settings.
 * @param feeds    RSS feed URLs to poll, each with a human label.
 * @param keywords case-insensitive terms; an article passes if its title or description contains
 *                 at least one keyword. Empty list = accept all articles.
 */
@ConfigurationProperties(prefix = "app.sources.mk-rss")
public record MkRssProperties(
        boolean enabled,
        RetrySettings retry,
        List<Feed> feeds,
        List<String> keywords
) {

    public record Feed(String url, String label) {
    }

    public MkRssProperties {
        feeds = feeds == null ? List.of() : feeds;
        keywords = keywords == null ? List.of() : keywords;
        retry = retry == null ? RetrySettings.defaults() : retry;
    }
}
