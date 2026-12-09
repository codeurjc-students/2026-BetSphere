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
    private long overdueAfterId;
    private int singleRequestCycles;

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
            List<Long> overdue = selectOverdue(now);
            // Reserve capacity for recovery without letting old fixtures consume every live request.
            boolean recoveryTurn = settings.maxRequestsPerCycle() > 1 || singleRequestCycles >= 4;
            int recentRequests = settings.maxRequestsPerCycle() - (!overdue.isEmpty() && recoveryTurn ? 1 : 0);
            List<Long> recent = recentRequests == 0 ? List.of() : selectRecent(now, recentRequests);
            int used = synchronize(recent, recentRequests, false);
            int recovered = synchronize(overdue, settings.maxRequestsPerCycle() - used, true);
            singleRequestCycles = recovered > 0 ? 0 : Math.min(singleRequestCycles + 1, 4);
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

    private List<Long> selectRecent(LocalDateTime now, int requests) {
        List<Long> selected = recentPage(now, afterId, requests);
        if (selected.isEmpty() && afterId != 0) {
            afterId = 0;
            selected = recentPage(now, afterId, requests);
        }
        return selected;
    }

    private List<Long> recentPage(LocalDateTime now, long cursor, int requests) {
        return references.findEligibleMatchIds(SportsDataProvider.FOOTBALL_DATA, ScoreRule.FOOTBALL,
                now.minus(settings.lookBack()), now.plus(settings.lookAhead()), cursor,
                PageRequest.of(0, settings.batchSize() * requests));
    }

    private List<Long> selectOverdue(LocalDateTime now) {
        List<Long> selected = overduePage(now, overdueAfterId);
        if (selected.isEmpty() && overdueAfterId != 0) {
            overdueAfterId = 0;
            selected = overduePage(now, overdueAfterId);
        }
        return selected;
    }

    private List<Long> overduePage(LocalDateTime now, long cursor) {
        return references.findOverdueMatchIds(SportsDataProvider.FOOTBALL_DATA, ScoreRule.FOOTBALL,
                now.minus(settings.lookBack()), cursor,
                PageRequest.of(0, settings.batchSize() * settings.maxRequestsPerCycle()));
    }

    private int synchronize(List<Long> selected, int requests, boolean overdue) {
        int limit = Math.min(selected.size(), settings.batchSize() * requests);
        int used = 0;
        for (int offset = 0; offset < limit; offset += settings.batchSize()) {
            List<Long> batch = List.copyOf(selected.subList(offset, Math.min(offset + settings.batchSize(), limit)));
            List<MatchSyncResult> results = synchronization.synchronizeAutomaticBatch(batch);
            // Each lane advances independently, including missing/conflicting fixtures.
            if (overdue) overdueAfterId = batch.getLast();
            else afterId = batch.getLast();
            used++;
            LOG.info("Automatic match synchronization ({}): {}", overdue ? "overdue recovery" : "recent", results);
        }
        return used;
    }
}
