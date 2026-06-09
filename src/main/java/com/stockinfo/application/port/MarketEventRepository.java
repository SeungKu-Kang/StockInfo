package com.stockinfo.application.port;

import com.stockinfo.domain.MarketEvent;

/**
 * Outbound port for persistence. The application core depends only on this interface, so the storage
 * technology (H2 now, PostgreSQL later) is swappable without touching domain or application logic.
 */
public interface MarketEventRepository {

    /** True if an event with this {@code (source, externalId)} pair has already been stored. */
    boolean exists(String source, String externalId);

    /** Number of stored events for a source — used to detect a source's first-ever poll (baseline). */
    long countBySource(String source);

    /** Persists a new event. Implementations must enforce uniqueness on {@code (source, externalId)}. */
    void save(MarketEvent event);
}
