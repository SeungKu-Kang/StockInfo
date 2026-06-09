package com.stockinfo.adapter.source.sec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.stockinfo.domain.MarketEvent;
import com.stockinfo.support.RetrySettings;
import java.time.Instant;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class SecEdgarSourceTest {

    // Two filings as SEC's parallel-array shape: an 8-K (kept) and a Form 4 (filtered out).
    private static final String BODY = """
            {
              "name": "NVIDIA CORP",
              "filings": {
                "recent": {
                  "accessionNumber": ["0001045810-26-000111", "0001045810-26-000110"],
                  "filingDate":      ["2026-06-05", "2026-06-04"],
                  "reportDate":      ["2026-06-05", ""],
                  "acceptanceDateTime": ["2026-06-05T21:12:55.000Z", "2026-06-04T10:00:00.000Z"],
                  "form":            ["8-K", "4"],
                  "primaryDocument": ["nvda-8k.htm", "form4.xml"],
                  "primaryDocDescription": ["FORM 8-K", ""]
                }
              }
            }
            """;

    @Test
    void mapsFilingsAndAppliesFormFilter() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(Matchers.containsString("/submissions/CIK0001045810.json")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(BODY, MediaType.APPLICATION_JSON));

        SecProperties props = new SecProperties(
                true,
                "StockInfo-Test (contact: test@example.com)",
                40,
                0,                                   // no rate-limit sleep in tests
                List.of("8-K"),                      // keep only 8-K
                new RetrySettings(1, 1, 1.0),
                List.of(new SecProperties.Company("0001045810", "NVDA")));
        SecEdgarSource source = new SecEdgarSource(props, builder);

        List<MarketEvent> events = source.fetchLatest();

        server.verify();
        assertThat(events).hasSize(1); // Form 4 filtered out
        MarketEvent e = events.get(0);
        assertThat(e.source()).isEqualTo("SEC");
        assertThat(e.type()).isEqualTo("8-K");
        assertThat(e.externalId()).isEqualTo("0001045810-26-000111");
        assertThat(e.title()).isEqualTo("NVDA 8-K — FORM 8-K");
        assertThat(e.summary()).contains("NVIDIA CORP").contains("filed 2026-06-05");
        assertThat(e.url())
                .isEqualTo("https://www.sec.gov/Archives/edgar/data/1045810/000104581026000111/nvda-8k.htm");
        assertThat(e.publishedAt()).isEqualTo(Instant.parse("2026-06-05T21:12:55Z"));
    }

    @Test
    void requiresUserAgent() {
        SecProperties props = new SecProperties(
                true, "  ", 40, 0, List.of(),
                new RetrySettings(1, 1, 1.0),
                List.of(new SecProperties.Company("0001045810", "NVDA")));

        try {
            new SecEdgarSource(props, RestClient.builder());
            assertThat(false).as("expected IllegalStateException for blank user-agent").isTrue();
        } catch (IllegalStateException expected) {
            assertThat(expected).hasMessageContaining("user-agent");
        }
    }
}
