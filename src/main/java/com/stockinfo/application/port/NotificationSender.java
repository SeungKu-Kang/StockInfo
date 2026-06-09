package com.stockinfo.application.port;

import com.stockinfo.domain.MarketEvent;

/**
 * Outbound port for push notifications. Slack is the first implementation; Discord (or email, etc.)
 * can be added by providing another bean implementing this interface.
 */
public interface NotificationSender {

    /** Sends a single event. Implementations should be best-effort and may throw on hard failure. */
    void send(MarketEvent event);
}
