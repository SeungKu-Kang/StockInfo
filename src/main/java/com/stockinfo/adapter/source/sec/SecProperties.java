package com.stockinfo.adapter.source.sec;

import com.stockinfo.support.RetrySettings;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * SEC EDGAR settings ({@code app.sources.sec}).
 *
 * @param enabled              whether the SEC source is active.
 * @param userAgent            REQUIRED by SEC: must identify your app and include a contact email,
 *                             e.g. "StockInfo/0.1 (contact: you@example.com)". Requests without it
 *                             receive HTTP 403.
 * @param maxFilingsPerCompany cap on how many recent filings to consider per company per poll.
 * @param minRequestIntervalMs minimum gap between SEC HTTP requests (rate-limit guard; SEC allows
 *                             ~10 req/s, so keep this >= ~100ms).
 * @param forms                form types to keep (e.g. 8-K, 10-Q). Empty list = keep all forms.
 * @param retry                exponential-backoff retry settings for SEC calls.
 * @param companies            watched companies by CIK (10-digit, zero-padded) with a display label.
 */
@ConfigurationProperties(prefix = "app.sources.sec")
public record SecProperties(
        boolean enabled,
        String userAgent,
        int maxFilingsPerCompany,
        long minRequestIntervalMs,
        List<String> forms,
        RetrySettings retry,
        List<Company> companies
) {

    public record Company(String cik, String label) {
    }

    public SecProperties {
        forms = forms == null ? List.of() : forms;
        companies = companies == null ? List.of() : companies;
        retry = retry == null ? RetrySettings.defaults() : retry;
        if (maxFilingsPerCompany <= 0) {
            maxFilingsPerCompany = 40;
        }
    }
}
