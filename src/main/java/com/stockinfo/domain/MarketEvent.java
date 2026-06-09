package com.stockinfo.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * The single normalized model every data source maps into.
 *
 * <p>Adding a new source means writing an adapter that produces {@link MarketEvent}s — nothing
 * downstream (dedup, storage, notification) needs to change.
 *
 * @param externalId source-native unique id used for deduplication. Examples:
 *                   SEC accession number ("0001045810-26-000123"),
 *                   FRED "{seriesId}:{observationDate}" ("DGS10:2026-06-01").
 * @param source     logical source name, e.g. "SEC" or "FRED".
 * @param type       source-specific classification, e.g. SEC form ("8-K") or "FRED_OBSERVATION".
 * @param title      short human-readable headline.
 * @param summary    optional longer description (may be blank).
 * @param url         canonical link a human can open to see the primary document.
 * @param publishedAt when the item became public at the source.
 * @param fetchedAt   when this service retrieved it.
 */
public record MarketEvent(
        String externalId,
        String source,
        String type,
        String title,
        String summary,
        String url,
        Instant publishedAt,
        Instant fetchedAt
) {
    public MarketEvent {
        Objects.requireNonNull(externalId, "externalId");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(fetchedAt, "fetchedAt");
    }
}
