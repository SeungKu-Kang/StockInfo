package com.stockinfo.adapter.source.fred;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * Maps the FRED observations response:
 * {@code GET https://api.stlouisfed.org/fred/series/observations?series_id=..&api_key=..&file_type=json}.
 *
 * <p>Verified against a live response (2026-06). {@code value} is a string and equals {@code "."}
 * when the observation is missing.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FredObservationsDto(List<Observation> observations) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Observation(String date, String value, String realtime_start, String realtime_end) {
    }
}
