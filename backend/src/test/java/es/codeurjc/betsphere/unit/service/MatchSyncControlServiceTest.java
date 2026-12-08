package es.codeurjc.betsphere.unit.service;

import static es.codeurjc.betsphere.model.SportsDataProvider.FOOTBALL_DATA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import java.util.NoSuchElementException;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import es.codeurjc.betsphere.model.ExternalMatchReference;
import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;
import es.codeurjc.betsphere.repository.MatchRepository;
import es.codeurjc.betsphere.service.MatchSyncControlService;

class MatchSyncControlServiceTest {
    private final MatchRepository matches = mock(MatchRepository.class);
    private final ExternalMatchReferenceRepository references = mock(ExternalMatchReferenceRepository.class);
    private final java.time.Instant now = java.time.Instant.parse("2026-12-08T12:00:00Z");
    private final MatchSyncControlService service = new MatchSyncControlService(matches, references,
            java.time.Clock.fixed(now, java.time.ZoneOffset.UTC), "PT5M");
    private final Match match = new Match();
    private final ExternalMatchReference reference = new ExternalMatchReference(FOOTBALL_DATA, 700L, match);

    @BeforeEach
    void setUp() {
        when(matches.findByIdForUpdate(10L)).thenReturn(Optional.of(match));
        when(references.findByMatchId(10L)).thenReturn(Optional.of(reference));
    }

    @Test
    void readsTheDefaultWithoutLockingOrWriting() {
        assertThat(service.getControl(10L).paused()).isFalse();
        assertThat(service.getControl(10L).lastSuccessfulSyncAt()).isNull();
        assertThat(service.getControl(10L).stale()).isTrue();
        verifyNoInteractions(matches);
        verify(references, never()).save(reference);
    }

    @Test
    void pausesAndResumesWithoutChangingMatchData() {
        java.time.Instant previousSync = java.time.Instant.parse("2026-12-08T12:00:00Z");
        reference.setLastSuccessfulSyncAt(previousSync);
        match.setGameStatus("PLAYING");
        match.setScore(es.codeurjc.betsphere.model.MatchScore.totals(3, 2));
        assertThat(service.setPaused(10L, true).paused()).isTrue();
        InOrder order = inOrder(matches, references);
        order.verify(matches).findByIdForUpdate(10L);
        order.verify(references).findByMatchId(10L);
        order.verify(references).save(reference);
        assertThat(service.setPaused(10L, false).paused()).isFalse();
        assertThat(service.getControl(10L).lastSuccessfulSyncAt()).isEqualTo(previousSync);
        assertThat(match.getGameStatus()).isEqualTo("PLAYING");
        assertThat(match.getScore()).isEqualTo(es.codeurjc.betsphere.model.MatchScore.totals(3, 2));
        verify(matches, never()).save(match);
    }

    @Test
    void repeatingAControlValueDoesNotWriteAgain() {
        service.setPaused(10L, true);
        clearInvocations(references);
        assertThat(service.setPaused(10L, true).paused()).isTrue();
        verify(references, never()).save(reference);
    }

    @Test
    void rejectsInvalidIdsMissingMatchesAndMissingMappings() {
        assertThatThrownBy(() -> service.setPaused(null, true)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.getControl(0L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.setPaused(99L, true)).isInstanceOf(NoSuchElementException.class);
        when(references.findByMatchId(10L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.setPaused(10L, true)).isInstanceOf(NoSuchElementException.class);
        verify(references, never()).save(reference);
    }

    @Test
    void distinguishesFreshMissingExpiredPausedAndFinalDataWithoutCallingTheProvider() {
        match.setGameStatus("PLAYING");
        reference.setLastSuccessfulSyncAt(now.minusSeconds(299));
        assertThat(service.getIfImported(10L).stale()).isFalse();
        assertThat(service.getIfImported(10L).provider()).isEqualTo("FOOTBALL_DATA");
        reference.setLastSuccessfulSyncAt(now.minusSeconds(300));
        assertThat(service.getIfImported(10L).stale()).isTrue();
        match.setGameStatus("FINISHED");
        assertThat(service.getIfImported(10L).stale()).isFalse();
        reference.setSyncPaused(true);
        assertThat(service.getIfImported(10L).stale()).isTrue();
        assertThat(service.getIfImported(99L)).isNull();
    }
}
