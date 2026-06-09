package com.stockinfo.adapter.source.finnhub;

import com.stockinfo.application.port.MarketDataSource;
import com.stockinfo.domain.MarketEvent;
import com.stockinfo.support.Retry;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Finnhub adapter. For each watched symbol it calls {@code /api/v1/company-news} over a rolling
 * lookback window and maps each article into a {@link MarketEvent} whose {@code externalId} is the
 * Finnhub article {@code id} — so a given article alerts exactly once regardless of which symbol
 * surfaced it.
 *
 * <p>If {@code finnhub.api-key} is blank the source skips silently (no exception).
 */
@Component
@ConditionalOnProperty(prefix = "app.sources.finnhub", name = "enabled", havingValue = "true", matchIfMissing = true)
public class FinnhubNewsSource implements MarketDataSource {

    private static final Logger log = LoggerFactory.getLogger(FinnhubNewsSource.class);
    private static final String BASE_URL = "https://finnhub.io";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final ParameterizedTypeReference<List<FinnhubNewsDto>> LIST_TYPE =
            new ParameterizedTypeReference<>() {};

    private final FinnhubProperties props;
    private final RestClient http;

    public FinnhubNewsSource(FinnhubProperties props, RestClient.Builder builder) {
        this.props = props;
        this.http = builder.baseUrl(BASE_URL).build();
    }

    @Override
    public String sourceName() {
        return "FINNHUB";
    }

    @Override
    public List<MarketEvent> fetchLatest() {
        if (props.apiKey() == null || props.apiKey().isBlank()) {
            log.info("FINNHUB source skipped — finnhub.api-key not configured (set FINNHUB_API_KEY).");
            return List.of();
        }

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate from = today.minusDays(props.lookbackDays());
        Instant fetchedAt = Instant.now();

        // Collect across symbols; id-keyed map deduplicates articles shared across symbols.
        Map<String, MarketEvent> byId = new LinkedHashMap<>();

        for (String symbol : props.symbols()) {
            try {
                fetchForSymbol(symbol, from, today, fetchedAt)
                        .forEach(e -> byId.putIfAbsent(e.externalId(), e));
            } catch (Exception ex) {
                log.warn("Finnhub fetch failed for symbol '{}': {}", symbol, ex.toString());
            }
        }

        return new ArrayList<>(byId.values());
    }

    private List<MarketEvent> fetchForSymbol(String symbol, LocalDate from, LocalDate to,
                                              Instant fetchedAt) {
        List<FinnhubNewsDto> articles = Retry.withBackoff(
                props.retry(),
                "Finnhub company-news symbol=" + symbol,
                () -> http.get()
                        .uri(uri -> uri.path("/api/v1/company-news")
                                .queryParam("symbol", symbol)
                                .queryParam("from", from.format(DATE_FMT))
                                .queryParam("to", to.format(DATE_FMT))
                                .queryParam("token", props.apiKey())
                                .build())
                        .retrieve()
                        .body(LIST_TYPE));

        if (articles == null) {
            return List.of();
        }

        List<MarketEvent> out = new ArrayList<>();
        for (FinnhubNewsDto a : articles) {
            if (a.url() == null || a.url().isBlank()) {
                continue;
            }
            out.add(toEvent(a, fetchedAt));
        }
        return out;
    }

    private MarketEvent toEvent(FinnhubNewsDto a, Instant fetchedAt) {
        String externalId = a.id() != 0 ? String.valueOf(a.id()) : a.url();
        Instant publishedAt = a.datetime() != 0 ? Instant.ofEpochSecond(a.datetime()) : null;
        return new MarketEvent(
                externalId,
                sourceName(),
                "FINNHUB_NEWS",
                a.headline(),
                a.summary(),
                a.url(),
                publishedAt,
                fetchedAt);
    }
}
