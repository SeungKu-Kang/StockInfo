package com.stockinfo.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Top-level application settings bound from the {@code app} prefix in application.yml.
 *
 * @param notifyOnFirstRun if false (recommended), each source's first poll is stored silently as a
 *                         baseline so you are not flooded on startup. Set true to alert on everything
 *                         immediately.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        boolean notifyOnFirstRun,
        Polling polling,
        Notification notification
) {

    public record Polling(long intervalMs, long initialDelayMs) {
    }

    public record Notification(Slack slack) {
        public record Slack(String webhookUrl) {
        }
    }
}
