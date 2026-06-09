package com.stockinfo.adapter.source.sec;

import com.stockinfo.application.port.MarketDataSource;
import com.stockinfo.domain.MarketEvent;
import com.stockinfo.support.RateLimiter;
import com.stockinfo.support.Retry;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * SEC EDGAR adapter. For each watched CIK it calls the official structured submissions API
 * {@code https://data.sec.gov/submissions/CIK{10-digit}.json} (no HTML scraping) and maps recent
 * filings into {@link MarketEvent}s.
 *
 * <p>Compliance &amp; resilience built in:
 * <ul>
 *   <li>Sends the SEC-required {@code User-Agent} header (configured contact email).</li>
 *   <li>A {@link RateLimiter} enforces a minimum gap between requests (SEC allows ~10 req/s).</li>
 *   <li>Each company call is wrapped in exponential-backoff {@link Retry}; a single company's failure
 *       is logged and skipped without aborting the rest.</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(prefix = "app.sources.sec", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SecEdgarSource implements MarketDataSource {

    private static final Logger log = LoggerFactory.getLogger(SecEdgarSource.class);
    private static final String BASE_URL = "https://data.sec.gov";
    private static final String ARCHIVES = "https://www.sec.gov/Archives/edgar/data";

    private final SecProperties props;
    private final RestClient http;
    private final RateLimiter rateLimiter;
    private final Set<String> formFilter;

    public SecEdgarSource(SecProperties props, RestClient.Builder builder) {
        this.props = props;
        String userAgent = props.userAgent();
        if (userAgent == null || userAgent.isBlank()) {
            throw new IllegalStateException(
                    "app.sources.sec.user-agent is required by SEC and must include a contact email");
        }
        // NOTE: do NOT set Accept-Encoding manually. The underlying JDK HTTP client only
        // transparently decompresses responses when it adds the header itself; setting it here
        // would hand Jackson raw gzip bytes and fail deserialization.
        this.http = builder
                .baseUrl(BASE_URL)
                .defaultHeader("User-Agent", userAgent)
                .build();
        this.rateLimiter = new RateLimiter(props.minRequestIntervalMs());
        this.formFilter = props.forms().stream()
                .map(s -> s.toUpperCase().trim())
                .collect(Collectors.toSet());
    }

    @Override
    public String sourceName() {
        return "SEC";
    }

    @Override
    public List<MarketEvent> fetchLatest() {
        List<MarketEvent> events = new ArrayList<>();
        Instant fetchedAt = Instant.now();

        for (SecProperties.Company company : props.companies()) {
            try {
                events.addAll(fetchForCompany(company, fetchedAt));
            } catch (Exception e) {
                // Per-company isolation so one bad CIK doesn't drop the others.
                log.warn("SEC fetch failed for {} (CIK {}): {}",
                        company.label(), company.cik(), e.toString());
            }
        }
        return events;
    }

    private List<MarketEvent> fetchForCompany(SecProperties.Company company, Instant fetchedAt) {
        String cik = normalizeCik(company.cik());
        SecSubmissionsDto dto = Retry.withBackoff(
                props.retry(),
                "SEC submissions " + company.label(),
                () -> {
                    rateLimiter.acquire();
                    return http.get()
                            .uri("/submissions/CIK{cik}.json", cik)
                            .retrieve()
                            .body(SecSubmissionsDto.class);
                });

        if (dto == null || dto.filings() == null || dto.filings().recent() == null) {
            return List.of();
        }
        SecSubmissionsDto.Recent r = dto.filings().recent();
        String companyName = dto.name() != null ? dto.name() : company.label();

        List<MarketEvent> out = new ArrayList<>();
        int count = size(r.accessionNumber());
        int limit = Math.min(count, props.maxFilingsPerCompany());
        for (int i = 0; i < limit; i++) {
            String form = at(r.form(), i);
            if (!formMatches(form)) {
                continue;
            }
            String accn = at(r.accessionNumber(), i);
            if (accn == null || accn.isBlank()) {
                continue;
            }
            out.add(toEvent(company, companyName, cik, r, i, accn, form, fetchedAt));
        }
        return out;
    }

    private MarketEvent toEvent(SecProperties.Company company, String companyName, String cik,
                                SecSubmissionsDto.Recent r, int i, String accn, String form,
                                Instant fetchedAt) {
        String filingDate = at(r.filingDate(), i);
        String reportDate = at(r.reportDate(), i);
        String acceptance = at(r.acceptanceDateTime(), i);
        String primaryDoc = at(r.primaryDocument(), i);
        String docDesc = at(r.primaryDocDescription(), i);

        String title = "%s %s".formatted(company.label(), form);
        if (docDesc != null && !docDesc.isBlank()) {
            title += " — " + docDesc;
        }

        StringBuilder summary = new StringBuilder(companyName);
        if (filingDate != null && !filingDate.isBlank()) {
            summary.append(" — filed ").append(filingDate);
        }
        if (reportDate != null && !reportDate.isBlank()) {
            summary.append(", period ").append(reportDate);
        }

        return new MarketEvent(
                accn,                               // externalId = SEC accession number
                sourceName(),
                form,
                title,
                summary.toString(),
                buildUrl(cik, accn, primaryDoc),
                parsePublishedAt(acceptance, filingDate),
                fetchedAt);
    }

    /** Builds the canonical SEC Archives link to the filing's primary document (or its index page). */
    private String buildUrl(String cik, String accn, String primaryDoc) {
        String cikNoZeros = String.valueOf(Long.parseLong(cik)); // archives path uses CIK w/o leading zeros
        String accnNoDashes = accn.replace("-", "");
        String leaf = (primaryDoc != null && !primaryDoc.isBlank())
                ? primaryDoc
                : accn + "-index.htm";
        return "%s/%s/%s/%s".formatted(ARCHIVES, cikNoZeros, accnNoDashes, leaf);
    }

    /** acceptanceDateTime is ISO-8601 (e.g. "2026-06-05T21:12:55.000Z"); fall back to filing date. */
    private Instant parsePublishedAt(String acceptance, String filingDate) {
        if (acceptance != null && !acceptance.isBlank()) {
            try {
                return Instant.parse(acceptance);
            } catch (RuntimeException ignore) {
                // fall through
            }
        }
        if (filingDate != null && !filingDate.isBlank()) {
            return LocalDate.parse(filingDate).atStartOfDay(ZoneOffset.UTC).toInstant();
        }
        return null;
    }

    private boolean formMatches(String form) {
        if (formFilter.isEmpty()) {
            return true;
        }
        return form != null && formFilter.contains(form.toUpperCase().trim());
    }

    /** Pads a CIK to the 10-digit, zero-filled form the submissions endpoint requires. */
    private static String normalizeCik(String cik) {
        String digits = cik.trim().replaceFirst("(?i)^cik", "");
        return String.format("%010d", Long.parseLong(digits));
    }

    private static int size(List<String> list) {
        return list == null ? 0 : list.size();
    }

    private static String at(List<String> list, int i) {
        return (list != null && i < list.size()) ? list.get(i) : null;
    }
}
