package com.stockinfo.adapter.source.newsapi;

import com.stockinfo.application.port.MarketDataSource;
import com.stockinfo.domain.MarketEvent;
import com.stockinfo.support.Retry;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * NewsAPI adapter. For each configured keyword it calls {@code /v2/everything} (language=en,
 * sorted by publishedAt) and maps each article into a {@link MarketEvent} whose {@code externalId}
 * is the article URL — so a given article alerts exactly once regardless of which keyword matched.
 *
 * <p>If {@code newsapi.api-key} is blank the source skips silently (no exception). The same
 * scheduler and dedup pipeline shared by all other sources applies here without modification.
 */
@Component
@ConditionalOnProperty(prefix = "app.sources.newsapi", name = "enabled", havingValue = "true", matchIfMissing = true)
public class NewsApiSource implements MarketDataSource {

    private static final Logger log = LoggerFactory.getLogger(NewsApiSource.class);
    private static final String BASE_URL = "https://newsapi.org";

    private final NewsApiProperties props;
    private final RestClient http;

    public NewsApiSource(NewsApiProperties props, RestClient.Builder builder) {
        this.props = props;
        this.http = builder.baseUrl(BASE_URL).build();
    }

    @Override
    public String sourceName() {
        return "NEWS";
    }

    @Override
    public List<MarketEvent> fetchLatest() {
        if (props.apiKey() == null || props.apiKey().isBlank()) {
            log.info("NEWS source skipped — newsapi.api-key not configured (set NEWSAPI_KEY).");
            return List.of();
        }

        // Collect across keywords; URL-keyed map deduplicates articles that match multiple keywords.
        Map<String, MarketEvent> byUrl = new LinkedHashMap<>();
        Instant fetchedAt = Instant.now();

        for (String keyword : props.keywords()) {
            try {
                fetchForKeyword(keyword, fetchedAt).forEach(e -> byUrl.putIfAbsent(e.url(), e));
            } catch (Exception ex) {
                log.warn("NewsAPI fetch failed for keyword '{}': {}", keyword, ex.toString());
            }
        }

        return new ArrayList<>(byUrl.values());
    }

    private List<MarketEvent> fetchForKeyword(String keyword, Instant fetchedAt) {
        NewsApiArticlesDto dto = Retry.withBackoff(
                props.retry(),
                "NewsAPI q=" + keyword,
                () -> http.get()
                        .uri(uri -> uri.path("/v2/everything")
                                .queryParam("q", keyword)
                                .queryParam("language", "en")
                                .queryParam("sortBy", "publishedAt")
                                .queryParam("pageSize", props.pageSize())
                                .queryParam("apiKey", props.apiKey())
                                .build())
                        .retrieve()
                        .body(NewsApiArticlesDto.class));

        if (dto == null || dto.articles() == null) {
            return List.of();
        }

        List<MarketEvent> out = new ArrayList<>();
        for (NewsApiArticlesDto.Article article : dto.articles()) {
            if (article.url() == null || article.url().isBlank()) {
                continue;
            }
            out.add(toEvent(article, fetchedAt));
        }
        return out;
    }

    private MarketEvent toEvent(NewsApiArticlesDto.Article article, Instant fetchedAt) {
        return new MarketEvent(
                article.url(),
                sourceName(),
                "NEWS_ARTICLE",
                article.title(),
                article.description(),
                article.url(),
                parsePublishedAt(article.publishedAt()),
                fetchedAt);
    }

    private Instant parsePublishedAt(String publishedAt) {
        if (publishedAt == null || publishedAt.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(publishedAt);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
