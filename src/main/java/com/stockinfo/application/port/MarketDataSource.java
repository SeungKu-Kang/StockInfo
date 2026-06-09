package com.stockinfo.application.port;

import com.stockinfo.domain.MarketEvent;
import java.util.List;

/**
 * Outbound port for an upstream data source.
 *
 * <p>To add a source (Finnhub, Polygon, …): implement this interface as a Spring {@code @Component}
 * that returns {@link MarketEvent}s. The scheduler picks it up automatically — no other wiring.
 *
 * <p>Implementations should be resilient about <em>their own</em> internal retries, but may throw if
 * a fetch ultimately fails; {@code IngestionService} isolates each source so one failure does not
 * stop the others.
 */
public interface MarketDataSource {

    /** Logical source name, stored on every event (e.g. "SEC", "FRED"). */
    String sourceName();

    /**
     * Returns the most recent items currently visible at the source. May include items already seen
     * on previous polls — deduplication happens downstream against {@link MarketEvent#externalId()}.
     */
    List<MarketEvent> fetchLatest();
}
