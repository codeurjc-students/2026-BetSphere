package es.codeurjc.betsphere.unit.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import es.codeurjc.betsphere.client.footballdata.FootballDataClientException;
import es.codeurjc.betsphere.config.MatchSyncProperties;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.model.SportsDataProvider;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;
import es.codeurjc.betsphere.service.MatchSyncScheduler;
import es.codeurjc.betsphere.service.MatchSyncService;

class MatchSyncSchedulerTest {
    private final ExternalMatchReferenceRepository references = mock(ExternalMatchReferenceRepository.class);
    private final MatchSyncService synchronization = mock(MatchSyncService.class);
    private final Clock clock = mock(Clock.class);
    private final Instant now = Instant.parse("2026-12-08T12:00:00Z");
    private final MatchSyncProperties settings = new MatchSyncProperties(Duration.ofMinutes(1), Duration.ofHours(2),
            Duration.ofHours(24), Duration.ofMinutes(5), 2, 2, ZoneId.of("Europe/Madrid"));
    private final MatchSyncScheduler scheduler = new MatchSyncScheduler(references, synchronization, settings, clock);

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(now);
        when(references.findEligibleMatchIds(any(), any(), any(), any(), anyLong(), any())).thenReturn(List.of());
        when(synchronization.synchronizeAutomaticBatch(anyList())).thenReturn(List.of());
    }

    @Test
    void selectsTheConfiguredTimeWindowAndSplitsTheSelectionIntoBoundedRequests() {
        when(references.findEligibleMatchIds(any(), any(), any(), any(), eq(0L), any()))
                .thenReturn(List.of(10L, 11L, 12L, 13L));
        scheduler.synchronizeEligible();
        verify(references).findEligibleMatchIds(SportsDataProvider.FOOTBALL_DATA, ScoreRule.FOOTBALL,
                LocalDateTime.of(2026, 12, 7, 13, 0), LocalDateTime.of(2026, 12, 8, 15, 0), 0L, PageRequest.of(0, 4));
        verify(synchronization).synchronizeAutomaticBatch(List.of(10L, 11L));
        verify(synchronization).synchronizeAutomaticBatch(List.of(12L, 13L));
        verifyNoMoreInteractions(synchronization);
        clearInvocations(references, synchronization);
        scheduler.synchronizeEligible();
        verifyNoInteractions(references, synchronization);
    }

    @Test
    void emptySelectionMakesNoProviderRequest() {
        scheduler.synchronizeEligible();
        verifyNoInteractions(synchronization);
    }

    @Test
    void cursorContinuesWithLaterIdsAndWrapsAroundAtTheEnd() {
        when(references.findEligibleMatchIds(any(), any(), any(), any(), eq(0L), any())).thenReturn(List.of(10L));
        scheduler.synchronizeEligible();
        when(clock.instant()).thenReturn(now.plusSeconds(60));
        scheduler.synchronizeEligible();
        verify(references).findEligibleMatchIds(any(), any(), any(), any(), eq(10L), any());
        verify(synchronization, times(2)).synchronizeAutomaticBatch(List.of(10L));
    }

    @Test
    void quotaFailureStopsTheCycleAndWaitsBeforeRetryingWithoutSleeping() {
        when(references.findEligibleMatchIds(any(), any(), any(), any(), anyLong(), any()))
                .thenReturn(List.of(10L, 11L, 12L, 13L));
        when(synchronization.synchronizeAutomaticBatch(List.of(10L, 11L)))
                .thenThrow(new FootballDataClientException("Quota reached", 429));
        scheduler.synchronizeEligible();
        verify(synchronization, never()).synchronizeAutomaticBatch(List.of(12L, 13L));
        clearInvocations(references, synchronization);
        when(clock.instant()).thenReturn(now.plusSeconds(60));
        scheduler.synchronizeEligible();
        verifyNoInteractions(references, synchronization);
        when(clock.instant()).thenReturn(now.plusSeconds(300));
        scheduler.synchronizeEligible();
        verify(synchronization).synchronizeAutomaticBatch(List.of(10L, 11L));
    }

    @Test
    void anUnexpectedFailureDoesNotKillFutureRunsOrKeepTheRunningGuardLocked() {
        when(references.findEligibleMatchIds(any(), any(), any(), any(), anyLong(), any()))
                .thenThrow(new IllegalStateException("private storage details"));
        scheduler.synchronizeEligible();
        when(clock.instant()).thenReturn(now.plusSeconds(300));
        doReturn(List.of(10L)).when(references).findEligibleMatchIds(any(), any(), any(), any(), anyLong(), any());
        scheduler.synchronizeEligible();
        verify(synchronization).synchronizeAutomaticBatch(List.of(10L));
    }

    @Test
    void doesNotStartAnOverlappingRun() {
        when(references.findEligibleMatchIds(any(), any(), any(), any(), anyLong(), any())).thenReturn(List.of(10L));
        when(synchronization.synchronizeAutomaticBatch(List.of(10L))).thenAnswer(call -> {
            scheduler.synchronizeEligible();
            return List.of();
        });
        scheduler.synchronizeEligible();
        verify(synchronization, times(1)).synchronizeAutomaticBatch(List.of(10L));
    }

    @Test
    void recoversOldFixturesWithoutUsingUpTheLiveRequest() {
        when(references.findEligibleMatchIds(any(), any(), any(), any(), anyLong(), any())).thenReturn(List.of(10L, 11L));
        when(references.findOverdueMatchIds(any(), any(), any(), anyLong(), any())).thenReturn(List.of(128L, 129L, 130L, 131L));
        scheduler.synchronizeEligible();
        verify(references).findOverdueMatchIds(SportsDataProvider.FOOTBALL_DATA, ScoreRule.FOOTBALL,
                LocalDateTime.of(2026, 12, 7, 13, 0), 0L, PageRequest.of(0, 4));
        verify(references).findEligibleMatchIds(any(), any(), any(), any(), eq(0L), eq(PageRequest.of(0, 2)));
        verify(synchronization).synchronizeAutomaticBatch(List.of(10L, 11L));
        verify(synchronization).synchronizeAutomaticBatch(List.of(128L, 129L));
        verifyNoMoreInteractions(synchronization);
        when(clock.instant()).thenReturn(now.plusSeconds(60));
        scheduler.synchronizeEligible();
        verify(references).findOverdueMatchIds(any(), any(), any(), eq(129L), any());
        verify(references).findEligibleMatchIds(any(), any(), any(), any(), eq(11L), any());
    }

    @Test
    void usesUnusedLiveCapacityForRecoveryAndWrapsItsOwnCursor() {
        when(references.findOverdueMatchIds(any(), any(), any(), eq(0L), any())).thenReturn(List.of(128L, 129L, 130L, 131L));
        scheduler.synchronizeEligible();
        verify(synchronization).synchronizeAutomaticBatch(List.of(128L, 129L));
        verify(synchronization).synchronizeAutomaticBatch(List.of(130L, 131L));
        when(clock.instant()).thenReturn(now.plusSeconds(60));
        scheduler.synchronizeEligible();
        verify(references).findOverdueMatchIds(any(), any(), any(), eq(131L), any());
        verify(synchronization, times(2)).synchronizeAutomaticBatch(List.of(128L, 129L));
    }

    @Test
    void aSingleRequestBudgetStillGivesRecoveryATurnWithoutExceedingItsLimit() {
        MatchSyncProperties limited = new MatchSyncProperties(Duration.ofMinutes(1), Duration.ofHours(2), Duration.ofHours(24),
                Duration.ofMinutes(5), 1, 1, ZoneId.of("Europe/Madrid"));
        MatchSyncScheduler single = new MatchSyncScheduler(references, synchronization, limited, clock);
        when(references.findEligibleMatchIds(any(), any(), any(), any(), anyLong(), any())).thenReturn(List.of(10L));
        when(references.findOverdueMatchIds(any(), any(), any(), anyLong(), any())).thenReturn(List.of(128L));
        for (int cycle = 0; cycle < 5; cycle++) {
            when(clock.instant()).thenReturn(now.plusSeconds(cycle * 60L));
            single.synchronizeEligible();
        }
        verify(synchronization, times(4)).synchronizeAutomaticBatch(List.of(10L));
        verify(synchronization).synchronizeAutomaticBatch(List.of(128L));
        verifyNoMoreInteractions(synchronization);
    }

    @Test
    void rejectsSettingsThatCouldFloodTheProvider() {
        assertThatThrownBy(() -> new MatchSyncProperties(Duration.ofSeconds(1), Duration.ZERO, Duration.ofDays(1),
                Duration.ofMinutes(5), 20, 2, ZoneId.of("UTC"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MatchSyncProperties(Duration.ofMinutes(1), Duration.ZERO, Duration.ofDays(1),
                Duration.ofMinutes(5), 20, 100, ZoneId.of("UTC"))).isInstanceOf(IllegalArgumentException.class);
    }
}
