package com.stockinfo.adapter.source.fred;

import com.stockinfo.application.port.MarketDataSource;
import com.stockinfo.domain.MarketEvent;
import com.stockinfo.support.Retry;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * FRED adapter. For each watched series it calls the official observations API
 * {@code https://api.stlouisfed.org/fred/series/observations} (sorted newest-first) and maps each
 * data point into a {@link MarketEvent} whose {@code externalId} is {@code "{seriesId}:{date}"} — so
 * a given observation date alerts exactly once.
 *
 * <p>Note: revisions to an already-seen date are intentionally not re-alerted in this MVP (dedup is
 * keyed on series+date, not on the realtime vintage).
 */
@Component
@ConditionalOnProperty(prefix = "app.sources.fred", name = "enabled", havingValue = "true", matchIfMissing = true)
public class FredSource implements MarketDataSource {

    private static final Logger log = LoggerFactory.getLogger(FredSource.class);
    private static final String BASE_URL = "https://api.stlouisfed.org/fred";
    private static final String MISSING_VALUE = ".";

    private final FredProperties props;
    private final RestClient http;

    public FredSource(FredProperties props, RestClient.Builder builder) {
        this.props = props;
        this.http = builder.baseUrl(BASE_URL).build();
    }

    @Override
    public String sourceName() {
        return "FRED";
    }

    @Override
    public List<MarketEvent> fetchLatest() {
        if (props.apiKey() == null || props.apiKey().isBlank()) {
            log.warn("FRED api-key is not configured (set FRED_API_KEY); skipping FRED this cycle.");
            return List.of();
        }

        List<MarketEvent> events = new ArrayList<>();
        Instant fetchedAt = Instant.now();

        for (FredProperties.Series series : props.series()) {
            try {
                events.addAll(fetchForSeries(series, fetchedAt));
            } catch (Exception e) {
                // Per-series isolation.
                log.warn("FRED fetch failed for {} ({}): {}", series.label(), series.id(), e.toString());
            }
        }
        return events;
    }

    private List<MarketEvent> fetchForSeries(FredProperties.Series series, Instant fetchedAt) {
        FredObservationsDto dto = Retry.withBackoff(
                props.retry(),
                "FRED observations " + series.id(),
                () -> http.get()
                        .uri(uri -> uri.path("/series/observations")
                                .queryParam("series_id", series.id())
                                .queryParam("api_key", props.apiKey())
                                .queryParam("file_type", "json")
                                .queryParam("sort_order", "desc")
                                .queryParam("limit", props.observationsPerSeries())
                                .build())
                        .retrieve()
                        .body(FredObservationsDto.class));

        if (dto == null || dto.observations() == null) {
            return List.of();
        }

        List<MarketEvent> out = new ArrayList<>();
        for (FredObservationsDto.Observation obs : dto.observations()) {
            if (obs.value() == null || MISSING_VALUE.equals(obs.value().trim())) {
                continue; // FRED uses "." for missing data points
            }
            out.add(toEvent(series, obs, fetchedAt));
        }
        return out;
    }

    private MarketEvent toEvent(FredProperties.Series series, FredObservationsDto.Observation obs,
                                Instant fetchedAt) {
        String externalId = series.id() + ":" + obs.date();
        String title = "%s (%s) = %s".formatted(series.label(), series.id(), obs.value());
        String summary = "New observation for %s on %s: %s".formatted(series.id(), obs.date(), obs.value());
        String url = "https://fred.stlouisfed.org/series/" + series.id();
        Instant publishedAt = parseDate(obs.date());

        return new MarketEvent(
                externalId,
                sourceName(),
                "FRED_OBSERVATION",
                title,
                summary,
                url,
                publishedAt,
                fetchedAt);
    }

    private Instant parseDate(String date) {
        try {
            return LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
