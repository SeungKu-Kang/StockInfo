package com.stockinfo.adapter.source.finnhub;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * One article from the Finnhub {@code /api/v1/company-news} response (a flat JSON array).
 *
 * <p>{@code id} is used as the dedup {@code externalId}; {@code datetime} is a Unix epoch second.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FinnhubNewsDto(long id, String headline, String summary, String url, long datetime) {
}
