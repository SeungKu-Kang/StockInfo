package com.stockinfo.adapter.source.mkrss;

import com.stockinfo.application.port.MarketDataSource;
import com.stockinfo.domain.MarketEvent;
import com.stockinfo.support.Retry;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * 매일경제 RSS adapter. Fetches configured feed URLs and maps each {@code <item>} into a
 * {@link MarketEvent}. No API key required — all endpoints are public.
 *
 * <p>{@code externalId} = {@code <guid>} (falls back to {@code <link>} when absent), so a given
 * article alerts exactly once even if it appears in multiple feeds.
 *
 * <p>XML parsing uses JDK-bundled JAXP with external-entity processing disabled (XXE-safe).
 */
@Component
@ConditionalOnProperty(prefix = "app.sources.mk-rss", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MkRssSource implements MarketDataSource {

    private static final Logger log = LoggerFactory.getLogger(MkRssSource.class);

    // RFC 822 date used by RSS pubDate, e.g. "Mon, 09 Jun 2026 10:30:00 +0900"
    private static final DateTimeFormatter PUB_DATE_FMT =
            DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss Z", Locale.ENGLISH);

    private final MkRssProperties props;
    private final RestClient http;

    public MkRssSource(MkRssProperties props, RestClient.Builder builder) {
        this.props = props;
        this.http = builder.build(); // full URLs per feed; no shared base URL
    }

    @Override
    public String sourceName() {
        return "MK_RSS";
    }

    @Override
    public List<MarketEvent> fetchLatest() {
        Map<String, MarketEvent> byId = new LinkedHashMap<>();
        Instant fetchedAt = Instant.now();

        for (MkRssProperties.Feed feed : props.feeds()) {
            try {
                fetchFeed(feed, fetchedAt).forEach(e -> byId.putIfAbsent(e.externalId(), e));
            } catch (Exception ex) {
                log.warn("MK RSS fetch failed for '{}': {}", feed.label(), ex.toString());
            }
        }

        return new ArrayList<>(byId.values());
    }

    private List<MarketEvent> fetchFeed(MkRssProperties.Feed feed, Instant fetchedAt)
            throws Exception {
        byte[] bytes = Retry.withBackoff(
                props.retry(),
                "MK RSS " + feed.label(),
                () -> http.get().uri(feed.url()).retrieve().body(byte[].class));

        if (bytes == null || bytes.length == 0) {
            return List.of();
        }

        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setExpandEntityReferences(false);

        Document doc = factory.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
        NodeList items = doc.getElementsByTagName("item");

        List<MarketEvent> out = new ArrayList<>();
        for (int i = 0; i < items.getLength(); i++) {
            Element item = (Element) items.item(i);
            String link = text(item, "link");
            if (link == null || link.isBlank()) {
                continue;
            }
            String title = text(item, "title");
            String description = text(item, "description");
            if (!matchesKeyword(title, description)) {
                continue;
            }

            String guid = text(item, "guid");
            String externalId = (guid != null && !guid.isBlank()) ? guid : link;

            out.add(new MarketEvent(
                    externalId,
                    sourceName(),
                    "MK_ARTICLE",
                    title,
                    description,
                    link,
                    parsePubDate(text(item, "pubDate")),
                    fetchedAt));
        }
        return out;
    }

    private boolean matchesKeyword(String title, String description) {
        if (props.keywords().isEmpty()) {
            return true; // no filter configured — accept all
        }
        String haystack = ((title != null ? title : "") + " " + (description != null ? description : ""))
                .toLowerCase(Locale.ROOT);
        return props.keywords().stream().anyMatch(k -> haystack.contains(k.toLowerCase(Locale.ROOT)));
    }

    private String text(Element el, String tag) {
        NodeList nodes = el.getElementsByTagName(tag);
        if (nodes.getLength() == 0) {
            return null;
        }
        String value = nodes.item(0).getTextContent();
        return value == null ? null : value.strip();
    }

    private Instant parsePubDate(String pubDate) {
        if (pubDate == null || pubDate.isBlank()) {
            return null;
        }
        try {
            return ZonedDateTime.parse(pubDate, PUB_DATE_FMT).toInstant();
        } catch (Exception e) {
            return null;
        }
    }
}
