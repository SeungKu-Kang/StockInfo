package com.stockinfo.adapter.source.newsapi;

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

class NewsApiSourceTest {

    private static final String BODY = """
            {
              "status": "ok",
              "totalResults": 2,
              "articles": [
                {
                  "title": "NVIDIA unveils next-gen AI chip",
                  "description": "NVIDIA today unveiled its next-generation AI chip at its annual developer conference.",
                  "url": "https://example.com/nvidia-ai-chip",
                  "publishedAt": "2026-06-09T10:30:00Z"
                },
                {
                  "title": "Article without URL",
                  "description": "This article has no URL and should be skipped.",
                  "url": "",
                  "publishedAt": "2026-06-09T09:00:00Z"
                }
              ]
            }
            """;

    @Test
    void mapsArticlesAndSkipsBlankUrls() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(Matchers.containsString("/v2/everything")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("q", "NVIDIA"))
                .andExpect(queryParam("language", "en"))
                .andExpect(queryParam("sortBy", "publishedAt"))
                .andExpect(queryParam("apiKey", "TEST_KEY"))
                .andRespond(withSuccess(BODY, MediaType.APPLICATION_JSON));

        NewsApiProperties props = new NewsApiProperties(
                true, "TEST_KEY", 10,
                new RetrySettings(1, 1, 1.0),
                List.of("NVIDIA"));
        NewsApiSource source = new NewsApiSource(props, builder);

        List<MarketEvent> events = source.fetchLatest();

        server.verify();
        assertThat(events).hasSize(1); // blank-url article is skipped
        MarketEvent e = events.get(0);
        assertThat(e.source()).isEqualTo("NEWS");
        assertThat(e.externalId()).isEqualTo("https://example.com/nvidia-ai-chip");
        assertThat(e.type()).isEqualTo("NEWS_ARTICLE");
        assertThat(e.title()).isEqualTo("NVIDIA unveils next-gen AI chip");
        assertThat(e.summary()).contains("next-generation AI chip");
        assertThat(e.url()).isEqualTo("https://example.com/nvidia-ai-chip");
        assertThat(e.publishedAt()).isNotNull();
    }

    @Test
    void returnsEmptyWhenApiKeyMissing() {
        NewsApiProperties props = new NewsApiProperties(
                true, "", 10,
                new RetrySettings(1, 1, 1.0),
                List.of("NVIDIA"));
        NewsApiSource source = new NewsApiSource(props, RestClient.builder());

        assertThat(source.fetchLatest()).isEmpty();
    }
}
