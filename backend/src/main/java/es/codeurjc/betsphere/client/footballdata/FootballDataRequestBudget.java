package es.codeurjc.betsphere.client.footballdata;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;

/** Shared rolling-minute budget for all requests made by this application's provider client. */
public class FootballDataRequestBudget {
    private final Clock clock;
    private final int requestsPerMinute;
    private final Duration quotaBackoff;
    private final Deque<Instant> requests = new ArrayDeque<>();
    private Instant blockedUntil = Instant.MIN;

    public FootballDataRequestBudget(Clock clock, int requestsPerMinute, Duration quotaBackoff) {
        if (requestsPerMinute < 1 || requestsPerMinute > 10 || quotaBackoff == null
                || quotaBackoff.compareTo(Duration.ofMinutes(1)) < 0) {
            throw new IllegalArgumentException("Football-Data requires a budget of 1-10 requests/minute and backoff >= 1 minute.");
        }
        this.clock = clock;
        this.requestsPerMinute = requestsPerMinute;
        this.quotaBackoff = quotaBackoff;
    }

    public synchronized void acquire() {
        Instant now = clock.instant();
        Instant cutoff = now.minusSeconds(60);
        while (!requests.isEmpty() && !requests.getFirst().isAfter(cutoff)) requests.removeFirst();
        if (now.isBefore(blockedUntil) || requests.size() >= requestsPerMinute) {
            throw new FootballDataClientException("Football-Data request budget exhausted. Try again later.", 429);
        }
        requests.addLast(now);
    }

    public synchronized void deferAfterQuotaResponse() {
        blockedUntil = clock.instant().plus(quotaBackoff);
    }
}
