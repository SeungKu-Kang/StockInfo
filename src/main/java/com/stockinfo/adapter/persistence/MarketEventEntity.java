package com.stockinfo.adapter.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

/**
 * JPA row for a stored event. The {@code (source, external_id)} unique constraint is the database-level
 * backstop for deduplication — even with concurrent writers, a duplicate insert fails rather than
 * producing a second alert.
 */
@Entity
@Table(
        name = "market_event",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_market_event_source_external_id",
                columnNames = {"source", "external_id"}),
        indexes = @Index(name = "idx_market_event_source", columnList = "source"))
public class MarketEventEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "external_id", nullable = false, length = 255)
    private String externalId;

    @Column(nullable = false, length = 32)
    private String source;

    @Column(length = 64)
    private String type;

    @Column(length = 512)
    private String title;

    @Column(length = 2000)
    private String summary;

    @Column(length = 1024)
    private String url;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;

    protected MarketEventEntity() {
        // for JPA
    }

    public MarketEventEntity(String externalId, String source, String type, String title,
                             String summary, String url, Instant publishedAt, Instant fetchedAt) {
        this.externalId = externalId;
        this.source = source;
        this.type = type;
        this.title = title;
        this.summary = summary;
        this.url = url;
        this.publishedAt = publishedAt;
        this.fetchedAt = fetchedAt;
    }

    public Long getId() {
        return id;
    }

    public String getExternalId() {
        return externalId;
    }

    public String getSource() {
        return source;
    }

    public String getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public String getSummary() {
        return summary;
    }

    public String getUrl() {
        return url;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getFetchedAt() {
        return fetchedAt;
    }
}
