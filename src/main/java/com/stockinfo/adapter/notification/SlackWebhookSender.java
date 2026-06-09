package com.stockinfo.adapter.notification;

import com.stockinfo.application.port.NotificationSender;
import com.stockinfo.config.AppProperties;
import com.stockinfo.domain.MarketEvent;
import com.stockinfo.support.Retry;
import com.stockinfo.support.RetrySettings;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Notification adapter that posts events to a Slack Incoming Webhook (the same JSON {@code {"text": …}}
 * payload Discord webhooks also accept at their {@code /slack} endpoint, so this works for both).
 *
 * <p>If no webhook URL is configured the sender becomes a logging no-op, so the service still runs in
 * local development without Slack set up.
 */
@Component
public class SlackWebhookSender implements NotificationSender {

    private static final Logger log = LoggerFactory.getLogger(SlackWebhookSender.class);
    private static final RetrySettings RETRY = new RetrySettings(3, 500L, 2.0);
    private static final DateTimeFormatter TS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    private final String webhookUrl;
    private final RestClient http;

    public SlackWebhookSender(AppProperties properties, RestClient.Builder builder) {
        this.webhookUrl = properties.notification() != null && properties.notification().slack() != null
                ? properties.notification().slack().webhookUrl()
                : null;
        this.http = builder.build();
        if (webhookUrl == null || webhookUrl.isBlank()) {
            log.warn("Slack webhook URL not configured (set SLACK_WEBHOOK_URL); notifications log only.");
        }
    }

    @Override
    public void send(MarketEvent event) {
        String text = format(event);
        if (webhookUrl == null || webhookUrl.isBlank()) {
            log.info("[notify:noop] {}", text.replace('\n', ' '));
            return;
        }
        Retry.withBackoff(RETRY, "Slack webhook", () -> {
            http.post()
                    .uri(webhookUrl)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("text", text))
                    .retrieve()
                    .toBodilessEntity();
            return null;
        });
    }

    private String format(MarketEvent e) {
        String icon = switch (e.source()) {
            case "SEC" -> "📜";   // 📜
            case "FRED" -> "📈";  // 📈
            default -> "🔔";       // 🔔
        };
        StringBuilder sb = new StringBuilder();
        sb.append(icon).append(" *").append(e.source()).append("* — ").append(e.title());
        if (e.summary() != null && !e.summary().isBlank()) {
            sb.append('\n').append(e.summary());
        }
        if (e.publishedAt() != null) {
            sb.append('\n').append("Published: ").append(TS.format(e.publishedAt()));
        }
        if (e.url() != null && !e.url().isBlank()) {
            sb.append('\n').append(e.url());
        }
        return sb.toString();
    }
}
