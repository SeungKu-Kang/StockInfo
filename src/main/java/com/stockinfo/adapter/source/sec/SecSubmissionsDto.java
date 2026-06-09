package com.stockinfo.adapter.source.sec;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * Maps the SEC submissions endpoint response:
 * {@code GET https://data.sec.gov/submissions/CIK{10-digit}.json}.
 *
 * <p>Verified against a live NVIDIA response (2026-06). Note {@code filings.recent} is NOT a list of
 * objects — it is a set of <b>parallel arrays</b> where index {@code i} across every array describes
 * one filing.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SecSubmissionsDto(String name, Filings filings) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Filings(Recent recent) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Recent(
            List<String> accessionNumber,
            List<String> filingDate,
            List<String> reportDate,
            List<String> acceptanceDateTime,
            List<String> form,
            List<String> primaryDocument,
            List<String> primaryDocDescription
    ) {
    }
}
