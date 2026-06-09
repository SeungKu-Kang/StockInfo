# StockInfo

A backend service that periodically polls **first-party structured data** for the semiconductor / AI
investing theme and pushes **only newly-arrived items** to Slack (or Discord).

- **Sources:** US company filings via **SEC EDGAR** (`data.sec.gov`), macro indicators via
  **FRED** (St. Louis Fed), company news via **Finnhub**, and Korean financial news via **매일경제 RSS**.
- **Polling:** every 5 minutes (configurable) using Spring `@Scheduled`.
- **Dedup:** each item's source-native id is recorded; already-seen items never re-alert.
- **Extensible:** adding a source = writing one adapter class. Nothing downstream changes.

> ⚠️ **No scraping.** Only official APIs / structured endpoints are used. Paywalled or
> terms-restricted sources (Bloomberg, Reuters, Seeking Alpha, X, …) are intentionally **out of
> scope** — those are for a human to read directly.

---

## Architecture (ports & adapters / hexagonal)

```
                       ┌─────────────────────────────────────────────┐
                       │              application (core)             │
   adapters (in)       │                                             │       adapters (out)
   PollingScheduler ──▶ │  IngestionService                           │
   (@Scheduled)        │   • iterate sources (isolated try/catch)    │
                       │   • dedup on (source, externalId)           │
                       │   • baseline-on-first-run                   │
                       │   • save new + notify                       │
                       │                                             │
                       │  ports:                                     │
                       │   MarketDataSource  ◀── SecEdgarSource      │  ← https://data.sec.gov
                       │                     ◀── FredSource          │  ← https://api.stlouisfed.org
                       │   MarketEventRepository ◀ JpaMarketEventStore│ → H2 / PostgreSQL
                       │   NotificationSender    ◀ SlackWebhookSender │ → Slack/Discord webhook
                       └─────────────────────────────────────────────┘
                          domain: MarketEvent (the one normalized model)
```

Every source maps its payload into the single `MarketEvent` record
(`externalId, source, type, title, summary, url, publishedAt, fetchedAt`). The application core knows
only the ports, so storage (H2 → PostgreSQL) and notification (Slack → Discord) swap without touching
business logic.

---

## Requirements

- **JDK 21** (Temurin/OpenJDK). Check with `java -version`.
  > This project was scaffolded on a machine without a JDK installed — install one before building.
- No local Gradle needed: use the bundled **Gradle wrapper** (`./gradlew`, `gradlew.bat`).

---

## Configuration (env vars)

| Variable            | Required        | Purpose |
|---------------------|-----------------|---------|
| `SEC_USER_AGENT`    | Yes (for SEC)   | SEC mandates a `User-Agent` with a contact email; requests without it get **HTTP 403**. Example: `MyApp/1.0 (contact: me@example.com)` |
| `FRED_API_KEY`      | Yes (for FRED)  | Free key — see below. |
| `FINNHUB_API_KEY`   | No (skips FINNHUB) | Free key from <https://finnhub.io>. If absent, the FINNHUB source logs "FINNHUB source skipped" and is otherwise harmless. |
| `SLACK_WEBHOOK_URL` | No (logs if unset) | Slack Incoming Webhook URL (Discord's `/slack` endpoint also works). |

Everything else (polling interval, watched CIKs, FRED series, form filter, retry, baseline flag)
lives in [`application.yml`](src/main/resources/application.yml). See
[`application-example.yml`](src/main/resources/application-example.yml) for the PostgreSQL switch.

### Getting the keys (all free)
- **FRED API key:** create an account at <https://fredaccount.stlouisfed.org/apikeys> → request a key.
- **Finnhub API key:** register at <https://finnhub.io> → *Get free API key* (free tier: 60 req/min, server-side allowed).
- **Slack webhook:** Slack workspace → *Apps* → **Incoming Webhooks** → add to a channel → copy URL.

---

## Run

PowerShell (Windows):

```powershell
$env:SEC_USER_AGENT   = "MyApp/1.0 (contact: me@example.com)"
$env:FRED_API_KEY     = "your-fred-key"
$env:SLACK_WEBHOOK_URL = "https://hooks.slack.com/services/T000/B000/XXXX"

.\gradlew.bat bootRun
```

bash/zsh (macOS/Linux):

```bash
export SEC_USER_AGENT="MyApp/1.0 (contact: me@example.com)"
export FRED_API_KEY="your-fred-key"
export SLACK_WEBHOOK_URL="https://hooks.slack.com/services/T000/B000/XXXX"

./gradlew bootRun
```

On startup the first poll per source is stored **silently as a baseline** (no alert storm). From the
next cycle on, only newly-appearing filings/observations are pushed. To alert on everything found at
the first poll, set `app.notify-on-first-run: true`.

### Tests

```bash
./gradlew test
```

Includes mock-based unit tests for both source adapters (`SecEdgarSourceTest`, `FredSourceTest`)
using Spring's `MockRestServiceServer` — no live network calls.

---

## How dedup & resilience work

- **Dedup key** = `(source, externalId)` with a DB unique constraint.
  - SEC `externalId` = **accession number** (e.g. `0001045810-26-000111`).
  - FRED `externalId` = `"{seriesId}:{observationDate}"` (e.g. `DGS10:2026-06-01`).
  - FINNHUB `externalId` = **article id** (integer; falls back to URL if id is 0).
  - MK_RSS `externalId` = **`<guid>`** (falls back to `<link>` when absent).
- **Baseline:** when `notify-on-first-run=false`, a source whose stored count is 0 has its first poll
  saved without notifying.
- **Isolation:** each source — and each company/series within it — runs in its own try/catch; one
  failure is logged and skipped, the rest continue.
- **Retry:** every upstream call uses exponential backoff (`retry.max-attempts`, `initial-delay-ms`,
  `multiplier`).
- **SEC rate limiting:** a `RateLimiter` enforces `min-request-interval-ms` between SEC requests
  (SEC allows ~10 req/s).

---

## Watched companies (CIK → ticker)

Verified live from `https://www.sec.gov/files/company_tickers.json` (2026-06):

| Ticker | CIK (10-digit) | Company |
|--------|----------------|---------|
| NVDA   | 0001045810 | NVIDIA Corp |
| AVGO   | 0001730168 | Broadcom Inc. |
| AMD    | 0000002488 | Advanced Micro Devices |
| TSM    | 0001046179 | Taiwan Semiconductor (ADR) |
| ASML   | 0000937966 | ASML Holding NV |
| MU     | 0000723125 | Micron Technology |
| INTC   | 0000050863 | Intel Corp |
| QCOM   | 0000804328 | Qualcomm Inc |
| ARM    | 0001973239 | Arm Holdings plc |

To add a company, look up its CIK by ticker in that JSON and add an entry under
`app.sources.sec.companies` (zero-pad the CIK to 10 digits).

---

## Adding a new source (e.g. Finnhub, Polygon)

1. Create `adapter/source/<name>/<Name>Source.java` implementing `MarketDataSource`.
2. Map the API response into `MarketEvent` (pick a stable `externalId` for dedup).
3. Register it as a `@Component` (optionally gate with `@ConditionalOnProperty`).

That's it — the scheduler auto-discovers all `MarketDataSource` beans; dedup, storage, and
notification are inherited for free.

> For lower latency than polling, a future step is a streaming adapter (SEC RSS push, or Finnhub /
> Polygon WebSocket) — same `MarketDataSource` port, different transport.

---

## Troubleshooting (Windows + non-ASCII path)

This project's path contains non-ASCII (Korean) characters. Two effects observed:

- **`./gradlew test` fails to launch the test worker** (`ClassNotFoundException: …GradleWorkerMain`
  or it can't load the `com.stockinfo…Test` classes). This is a Gradle-on-Windows limitation with
  non-ASCII paths, **not** a code problem — the tests themselves pass. Workarounds, easiest first:
  1. Enable Windows *Settings → Time & Language → Language → Administrative language settings →
     "Beta: Use Unicode UTF-8 for worldwide language support"* and reboot.
  2. Or run from an ASCII-only path: copy the project to e.g. `C:\stockinfo` and
     `./gradlew test` there.
  3. Or point Gradle's caches/temp at ASCII paths:
     ```powershell
     $env:GRADLE_USER_HOME = "C:\gradle-home"
     .\gradlew.bat "-Dorg.gradle.jvmargs=-Djava.io.tmpdir=C:\gradle-tmp" test
     ```
- **`./gradlew bootRun` works fine in place** — the app JVM loads its classes without issue.

## Endpoints used (verified against live responses, 2026-06)

| Source  | Endpoint | Notes |
|---------|----------|-------|
| SEC     | `GET https://data.sec.gov/submissions/CIK{10-digit}.json` | `filings.recent` is **parallel arrays**; `User-Agent` required. |
| SEC     | `GET https://www.sec.gov/files/company_tickers.json` | ticker → CIK mapping (used to build the watchlist). |
| FRED    | `GET https://api.stlouisfed.org/fred/series/observations?series_id=..&api_key=..&file_type=json&sort_order=desc&limit=N` | `observations[].value` is a string; `"."` = missing. |
| Finnhub  | `GET https://finnhub.io/api/v1/company-news?symbol=..&from=..&to=..&token=..` | Free tier: 60 req/min. `externalId` = article `id`. |
| MK RSS   | `GET https://www.mk.co.kr/rss/{feedId}/` | 공개 RSS (인증 불필요). `externalId` = `<guid>`. pubDate 한국시각(+0900). |
```
