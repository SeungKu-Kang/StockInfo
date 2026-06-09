package com.stockinfo.adapter.source.mkrss;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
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

class MkRssSourceTest {

    private static final String FEED_URL = "https://www.mk.co.kr/rss/40300001/";

    private static final String RSS_BODY = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <title>매일경제 주요뉴스</title>
                <item>
                  <title>NVIDIA, 차세대 AI 반도체 발표</title>
                  <link>https://www.mk.co.kr/news/business/12345678</link>
                  <description>NVIDIA가 새로운 블랙웰 아키텍처 기반 AI 반도체를 발표했다.</description>
                  <pubDate>Mon, 09 Jun 2026 10:30:00 +0900</pubDate>
                  <guid>https://www.mk.co.kr/news/business/12345678</guid>
                </item>
                <item>
                  <title>오늘의 부동산 시장 동향</title>
                  <link>https://www.mk.co.kr/news/realestate/99999999</link>
                  <description>아파트 매매 가격이 상승세를 보이고 있다.</description>
                  <pubDate>Mon, 09 Jun 2026 09:30:00 +0900</pubDate>
                  <guid>https://www.mk.co.kr/news/realestate/99999999</guid>
                </item>
                <item>
                  <title>링크 없는 기사</title>
                  <link></link>
                  <description>링크가 없어 스킵되어야 한다.</description>
                  <pubDate>Mon, 09 Jun 2026 09:00:00 +0900</pubDate>
                  <guid></guid>
                </item>
              </channel>
            </rss>
            """;

    @Test
    void mapsItemsAndFiltersUnrelatedArticles() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(Matchers.containsString("mk.co.kr")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(RSS_BODY, MediaType.APPLICATION_XML));

        MkRssProperties props = new MkRssProperties(
                true,
                new RetrySettings(1, 1, 1.0),
                List.of(new MkRssProperties.Feed(FEED_URL, "MK 주요뉴스")),
                List.of("반도체", "AI", "NVIDIA"));
        MkRssSource source = new MkRssSource(props, builder);

        List<MarketEvent> events = source.fetchLatest();

        server.verify();
        // 부동산 기사와 링크 없는 기사는 제외, 반도체/AI 기사만 통과
        assertThat(events).hasSize(1);
        MarketEvent e = events.get(0);
        assertThat(e.source()).isEqualTo("MK_RSS");
        assertThat(e.externalId()).isEqualTo("https://www.mk.co.kr/news/business/12345678");
        assertThat(e.type()).isEqualTo("MK_ARTICLE");
        assertThat(e.title()).isEqualTo("NVIDIA, 차세대 AI 반도체 발표");
        assertThat(e.summary()).contains("블랙웰");
        assertThat(e.url()).isEqualTo("https://www.mk.co.kr/news/business/12345678");
        assertThat(e.publishedAt()).isNotNull();
    }

    @Test
    void acceptsAllArticlesWhenKeywordsEmpty() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(Matchers.containsString("mk.co.kr")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(RSS_BODY, MediaType.APPLICATION_XML));

        MkRssProperties props = new MkRssProperties(
                true,
                new RetrySettings(1, 1, 1.0),
                List.of(new MkRssProperties.Feed(FEED_URL, "MK 주요뉴스")),
                List.of()); // keywords 비어있으면 전체 허용
        MkRssSource source = new MkRssSource(props, builder);

        List<MarketEvent> events = source.fetchLatest();

        server.verify();
        assertThat(events).hasSize(2); // 링크 없는 기사만 제외
    }
}
