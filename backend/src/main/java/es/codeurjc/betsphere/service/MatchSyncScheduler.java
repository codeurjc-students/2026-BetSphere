package es.codeurjc.betsphere.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import es.codeurjc.betsphere.client.footballdata.FootballDataClientException;
import es.codeurjc.betsphere.config.MatchSyncProperties;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.model.SportsDataProvider;
import es.codeurjc.betsphere.model.importing.MatchSyncResult;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;

@Component
@ConditionalOnProperty(name = "betsphere.sync.enabled", havingValue = "true")
public class MatchSyncScheduler {
    private static final Logger LOG = LoggerFactory.getLogger(MatchSyncScheduler.class);
    private final ExternalMatchReferenceRepository references;
    private final MatchSyncService synchronization;
    private final MatchSyncProperties settings;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean();
    private Instant nextAttemptAt = Instant.MIN;
    private long afterId;

    public MatchSyncScheduler(ExternalMatchReferenceRepository references, MatchSyncService synchronization,
            MatchSyncProperties settings, Clock clock) {
        this.references = references;
        this.synchronization = synchronization;
        this.settings = settings;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${betsphere.sync.interval:PT1M}", initialDelayString = "${betsphere.sync.interval:PT1M}")
    public void synchronizeEligible() {
        if (!running.compareAndSet(false, true)) return;
        try {
            if (clock.instant().isBefore(nextAttemptAt)) return;
            LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), settings.matchZone());
            List<Long> eligible = select(now, afterId);
            if (eligible.isEmpty() && afterId != 0) {
                afterId = 0;
                eligible = select(now, afterId);
            }
            for (int offset = 0; offset < eligible.size(); offset += settings.batchSize()) {
                List<Long> batch = List.copyOf(eligible.subList(offset, Math.min(offset + settings.batchSize(), eligible.size())));
                List<MatchSyncResult> results = synchronization.synchronizeAutomaticBatch(batch);
                // Advance even when individual fixtures are missing/conflicting, preventing starvation of later IDs.
                afterId = batch.getLast();
                LOG.info("Automatic match synchronization: {}", results);
            }
            nextAttemptAt = clock.instant().plus(settings.interval());
        } catch (FootballDataClientException exception) {
            nextAttemptAt = clock.instant().plus(settings.retryBackoff());
            LOG.warn("Automatic match synchronization deferred; provider status={}, retry at={}",
                    exception.getHttpStatus(), nextAttemptAt);
        } catch (RuntimeException exception) {
            nextAttemptAt = clock.instant().plus(settings.retryBackoff());
            // Do not include SQL, transport details or secrets in scheduled-task logs.
            LOG.warn("Automatic match synchronization deferred; error={}, retry at={}",
                    exception.getClass().getSimpleName(), nextAttemptAt);
        } finally {
            running.set(false);
        }
    }

    private List<Long> select(LocalDateTime now, long cursor) {
        return references.findEligibleMatchIds(SportsDataProvider.FOOTBALL_DATA, ScoreRule.FOOTBALL,
                now.minus(settings.lookBack()), now.plus(settings.lookAhead()), cursor,
                PageRequest.of(0, settings.batchSize() * settings.maxRequestsPerCycle()));
    }
}
