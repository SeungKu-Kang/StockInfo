package com.stockinfo.adapter.persistence;

import com.stockinfo.application.port.MarketEventRepository;
import com.stockinfo.domain.MarketEvent;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

/**
 * Persistence adapter: implements the {@link MarketEventRepository} port using Spring Data JPA.
 * Translates between the domain {@link MarketEvent} record and {@link MarketEventEntity}.
 */
@Repository
public class JpaMarketEventStore implements MarketEventRepository {

    private final SpringDataMarketEventRepository jpa;

    public JpaMarketEventStore(SpringDataMarketEventRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public boolean exists(String source, String externalId) {
        return jpa.existsBySourceAndExternalId(source, externalId);
    }

    @Override
    public long countBySource(String source) {
        return jpa.countBySource(source);
    }

    @Override
    public void save(MarketEvent e) {
        try {
            jpa.save(new MarketEventEntity(
                    e.externalId(), e.source(), e.type(), e.title(),
                    e.summary(), e.url(), e.publishedAt(), e.fetchedAt()));
        } catch (DataIntegrityViolationException dup) {
            // Lost a race to the unique constraint — already stored by another writer; safe to ignore.
        }
    }
}
