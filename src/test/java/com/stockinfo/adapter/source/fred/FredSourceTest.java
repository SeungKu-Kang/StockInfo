package com.stockinfo.adapter.source.fred;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.stockinfo.domain.MarketEvent;
import com.stockinfo.support.RetrySettings;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class FredSourceTest {

    private static final String BODY = """
            {
              "observations": [
                {"realtime_start":"2026-06-09","realtime_end":"2026-06-09","date":"2026-06-06","value":"4.33"},
                {"realtime_start":"2026-06-09","realtime_end":"2026-06-09","date":"2026-06-05","value":"."}
              ]
            }
            """;

    @Test
    void mapsObservationsAndSkipsMissingValues() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(Matchers.containsString("/series/observations")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("series_id", "DFF"))
                .andExpect(queryParam("api_key", "TEST_KEY"))
                .andExpect(queryParam("file_type", "json"))
                .andExpect(queryParam("sort_order", "desc"))
                .andRespond(withSuccess(BODY, MediaType.APPLICATION_JSON));

        FredProperties props = new FredProperties(
                true, "TEST_KEY", 5,
                new RetrySettings(1, 1, 1.0),
                List.of(new FredProperties.Series("DFF", "Federal Funds Effective Rate")));
        FredSource source = new FredSource(props, builder);

        List<MarketEvent> events = source.fetchLatest();

        server.verify();
        assertThat(events).hasSize(1); // the "." observation is skipped
        MarketEvent e = events.get(0);
        assertThat(e.source()).isEqualTo("FRED");
        assertThat(e.externalId()).isEqualTo("DFF:2026-06-06");
        assertThat(e.type()).isEqualTo("FRED_OBSERVATION");
        assertThat(e.title()).contains("Federal Funds Effective Rate").contains("4.33");
        assertThat(e.url()).isEqualTo("https://fred.stlouisfed.org/series/DFF");
        assertThat(e.publishedAt()).isNotNull();
    }

    @Test
    void returnsEmptyWhenApiKeyMissing() {
        FredProperties props = new FredProperties(
                true, "", 5, new RetrySettings(1, 1, 1.0),
                List.of(new FredProperties.Series("DFF", "Federal Funds Effective Rate")));
        FredSource source = new FredSource(props, RestClient.builder());

        assertThat(source.fetchLatest()).isEmpty();
    }
}
