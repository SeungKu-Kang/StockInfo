package com.stockinfo.adapter.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository for {@link MarketEventEntity}. Internal to the persistence adapter. */
public interface SpringDataMarketEventRepository extends JpaRepository<MarketEventEntity, Long> {

    boolean existsBySourceAndExternalId(String source, String externalId);

    long countBySource(String source);
}
