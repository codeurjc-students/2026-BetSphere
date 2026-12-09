package es.codeurjc.betsphere.config;

import java.time.Duration;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("betsphere.sync")
public record MatchSyncProperties(Duration interval, Duration lookAhead, Duration lookBack,
        Duration retryBackoff, int batchSize, int maxRequestsPerCycle, ZoneId matchZone) {
    public MatchSyncProperties {
        if (interval == null || interval.compareTo(Duration.ofMinutes(1)) < 0
                || lookAhead == null || lookAhead.isNegative() || lookBack == null || lookBack.isNegative()
                || retryBackoff == null || retryBackoff.compareTo(interval) < 0
                || batchSize < 1 || batchSize > 50 || maxRequestsPerCycle < 1 || maxRequestsPerCycle > 5
                || matchZone == null) {
            throw new IllegalArgumentException("Invalid match synchronization settings: interval >= 1 minute, "
                    + "backoff >= interval, batch size 1-50 and requests per cycle 1-5 are required.");
        }
    }
}
