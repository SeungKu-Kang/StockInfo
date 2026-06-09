package com.stockinfo.adapter.source.finnhub;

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

class FinnhubNewsSourceTest {

    private static final String BODY = """
            [
              {
                "id": 7285816,
                "headline": "NVIDIA beats quarterly earnings expectations",
                "summary": "NVIDIA reported strong earnings driven by data center demand.",
                "url": "https://example.com/nvda-earnings",
                "datetime": 1749460200
              },
              {
                "id": 7285817,
                "headline": "Article without URL",
                "summary": "This article has no URL and should be skipped.",
                "url": "",
                "datetime": 1749460200
              }
            ]
            """;

    @Test
    void mapsArticlesAndSkipsBlankUrls() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(Matchers.containsString("/api/v1/company-news")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("symbol", "NVDA"))
                .andExpect(queryParam("token", "TEST_KEY"))
                .andRespond(withSuccess(BODY, MediaType.APPLICATION_JSON));

        FinnhubProperties props = new FinnhubProperties(
                true, "TEST_KEY", 7,
                new RetrySettings(1, 1, 1.0),
                List.of("NVDA"));
        FinnhubNewsSource source = new FinnhubNewsSource(props, builder);

        List<MarketEvent> events = source.fetchLatest();

        server.verify();
        assertThat(events).hasSize(1); // blank-url article is skipped
        MarketEvent e = events.get(0);
        assertThat(e.source()).isEqualTo("FINNHUB");
        assertThat(e.externalId()).isEqualTo("7285816");
        assertThat(e.type()).isEqualTo("FINNHUB_NEWS");
        assertThat(e.title()).isEqualTo("NVIDIA beats quarterly earnings expectations");
        assertThat(e.summary()).contains("data center demand");
        assertThat(e.url()).isEqualTo("https://example.com/nvda-earnings");
        assertThat(e.publishedAt()).isNotNull();
    }

    @Test
    void returnsEmptyWhenApiKeyMissing() {
        FinnhubProperties props = new FinnhubProperties(
                true, "", 7,
                new RetrySettings(1, 1, 1.0),
                List.of("NVDA"));
        FinnhubNewsSource source = new FinnhubNewsSource(props, RestClient.builder());

        assertThat(source.fetchLatest()).isEmpty();
    }
}
