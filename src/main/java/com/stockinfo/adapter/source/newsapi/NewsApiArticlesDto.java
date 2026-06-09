package com.stockinfo.adapter.source.newsapi;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * Maps the NewsAPI {@code /v2/everything} response.
 *
 * <p>{@code publishedAt} is an ISO-8601 UTC string (e.g. {@code "2026-06-09T10:30:00Z"}).
 * {@code url} is used as the dedup {@code externalId}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record NewsApiArticlesDto(String status, List<Article> articles) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Article(String title, String description, String url, String publishedAt) {
    }
}
