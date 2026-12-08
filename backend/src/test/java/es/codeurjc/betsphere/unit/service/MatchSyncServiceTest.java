package es.codeurjc.betsphere.unit.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static es.codeurjc.betsphere.model.SportsDataProvider.FOOTBALL_DATA;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import es.codeurjc.betsphere.client.footballdata.*;
import es.codeurjc.betsphere.model.*;
import es.codeurjc.betsphere.model.importing.*;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;
import es.codeurjc.betsphere.service.*;

class MatchSyncServiceTest {
    private final ExternalMatchReferenceRepository references = mock(ExternalMatchReferenceRepository.class);
    private final FootballDataClient client = mock(FootballDataClient.class);
    private final MatchSyncWriter writer = mock(MatchSyncWriter.class);
    private final MatchSyncService service = new MatchSyncService(references, client, writer);
    private final User author = new User();

    @BeforeEach
    void setUp() {
        author.setId(1L);
        author.setUsername("admin");
        when(references.findByMatchId(10L)).thenReturn(Optional.of(new ExternalMatchReference(FOOTBALL_DATA, 700L, new Match())));
    }

    @Test
    void fetchesTheExternalIdBeforeEnteringTheWriter() {
        ExternalMatchData fixture = new ExternalMatchData(700L, "PD", 2026, null, ExternalMatchStatus.PLAYING, null, null, 2, 1);
        MatchSyncResult expected = new MatchSyncResult(10L, MatchSyncOutcome.UPDATED);
        when(client.fetchMatches(List.of(700L))).thenReturn(List.of(fixture));
        when(writer.write(10L, null, fixture, author)).thenReturn(expected);
        assertThat(service.synchronize(10L, author)).isEqualTo(expected);
        InOrder order = inOrder(client, writer);
        order.verify(client).fetchMatches(List.of(700L));
        order.verify(writer).write(10L, null, fixture, author);
    }

    @Test
    void emptyFeedLeavesTheDatabaseUntouched() {
        when(client.fetchMatches(List.of(700L))).thenReturn(List.of());
        assertThat(service.synchronize(10L, author).outcome()).isEqualTo(MatchSyncOutcome.MISSING_FROM_FEED);
        verifyNoInteractions(writer);
    }

    @Test
    void providerFailureNeverReachesTheWriter() {
        when(client.fetchMatches(List.of(700L))).thenThrow(new FootballDataClientException("Rate limited", 429));
        assertThatThrownBy(() -> service.synchronize(10L, author)).isInstanceOf(FootballDataClientException.class);
        verifyNoInteractions(writer);
    }

    @Test
    void missingMappingAndInvalidRequestsNeverContactTheProvider() {
        assertThatThrownBy(() -> service.synchronize(99L, author)).isInstanceOf(java.util.NoSuchElementException.class);
        assertThatThrownBy(() -> service.synchronize(null, author)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.synchronize(0L, author)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.synchronize(10L, null)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(client, writer);
    }

    @Test
    void batchUsesOneRequestAndAssociatesReorderedResultsByExternalId() {
        ExternalMatchData first = fixture(700L);
        ExternalMatchData second = fixture(701L);
        addSecondMapping();
        when(client.fetchMatches(List.of(700L, 701L))).thenReturn(List.of(second, first));
        MatchSyncResult firstResult = new MatchSyncResult(10L, MatchSyncOutcome.UPDATED);
        MatchSyncResult secondResult = new MatchSyncResult(11L, MatchSyncOutcome.UNCHANGED);
        when(writer.write(10L, null, first, author)).thenReturn(firstResult);
        when(writer.write(11L, null, second, author)).thenReturn(secondResult);

        assertThat(service.synchronizeBatch(List.of(10L, 11L, 10L), author)).containsExactly(firstResult, secondResult);

        InOrder order = inOrder(client, writer);
        order.verify(client).fetchMatches(List.of(700L, 701L));
        order.verify(writer).write(10L, null, first, author);
        order.verify(writer).write(11L, null, second, author);
        verifyNoMoreInteractions(client, writer);
        verify(references, times(1)).findByMatchId(10L);
    }

    @Test
    void batchReportsMissingFixturesAndWritesOnlyThoseReturned() {
        ExternalMatchData second = fixture(701L);
        addSecondMapping();
        when(client.fetchMatches(List.of(700L, 701L))).thenReturn(List.of(second));
        MatchSyncResult result = new MatchSyncResult(11L, MatchSyncOutcome.UPDATED);
        when(writer.write(11L, null, second, author)).thenReturn(result);

        assertThat(service.synchronizeBatch(List.of(10L, 11L), author)).containsExactly(
                new MatchSyncResult(10L, MatchSyncOutcome.MISSING_FROM_FEED), result);
        verify(writer).write(11L, null, second, author);
        verifyNoMoreInteractions(writer);
    }

    @Test
    void batchContinuesAfterAFixtureConflict() {
        ExternalMatchData first = fixture(700L);
        ExternalMatchData second = fixture(701L);
        addSecondMapping();
        when(client.fetchMatches(List.of(700L, 701L))).thenReturn(List.of(first, second));
        when(writer.write(10L, null, first, author)).thenThrow(new IllegalStateException("Mapping changed"));
        MatchSyncResult result = new MatchSyncResult(11L, MatchSyncOutcome.UPDATED);
        when(writer.write(11L, null, second, author)).thenReturn(result);

        assertThat(service.synchronizeBatch(List.of(10L, 11L), author)).containsExactly(
                new MatchSyncResult(10L, MatchSyncOutcome.CONFLICT), result);
    }

    @Test
    void batchContinuesAfterADatabaseWriteFailure() {
        ExternalMatchData first = fixture(700L);
        ExternalMatchData second = fixture(701L);
        addSecondMapping();
        when(client.fetchMatches(List.of(700L, 701L))).thenReturn(List.of(first, second));
        when(writer.write(10L, null, first, author)).thenThrow(new org.springframework.dao.DataIntegrityViolationException("Conflict"));
        MatchSyncResult result = new MatchSyncResult(11L, MatchSyncOutcome.UPDATED);
        when(writer.write(11L, null, second, author)).thenReturn(result);

        assertThat(service.synchronizeBatch(List.of(10L, 11L), author)).containsExactly(
                new MatchSyncResult(10L, MatchSyncOutcome.WRITE_FAILED), result);
    }

    @Test
    void batchValidatesTheEntireResponseBeforeWritingAnything() {
        ExternalMatchData first = fixture(700L);
        when(client.fetchMatches(List.of(700L))).thenReturn(List.of(first, fixture(999L)));
        assertThatThrownBy(() -> service.synchronizeBatch(List.of(10L), author)).isInstanceOf(IllegalStateException.class);
        when(client.fetchMatches(List.of(700L))).thenReturn(List.of(first, first));
        assertThatThrownBy(() -> service.synchronizeBatch(List.of(10L), author)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(writer);
    }

    @Test
    void batchProviderFailureNeverStartsAnyWrites() {
        when(client.fetchMatches(List.of(700L))).thenThrow(new FootballDataClientException("Rate limited", 429));
        assertThatThrownBy(() -> service.synchronizeBatch(List.of(10L), author)).isInstanceOf(FootballDataClientException.class);
        verifyNoInteractions(writer);
    }

    @Test
    void batchValidatesAllTargetsBeforeHttpAndSkipsEmptySelections() {
        assertThat(service.synchronizeBatch(List.of(), author)).isEmpty();
        assertThatThrownBy(() -> service.synchronizeBatch(null, author)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.synchronizeBatch(List.of(0L), author)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.synchronizeBatch(List.of(10L), null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.synchronizeBatch(List.of(10L, 99L), author)).isInstanceOf(java.util.NoSuchElementException.class);
        verifyNoInteractions(client, writer);
    }

    private ExternalMatchData fixture(Long externalId) {
        return new ExternalMatchData(externalId, "PD", 2026, null, ExternalMatchStatus.PLAYING, null, null, 2, 1);
    }

    @Test
    void pausedSingleAndEntirelyPausedBatchNeverContactTheProvider() {
        ExternalMatchReference reference = new ExternalMatchReference(FOOTBALL_DATA, 700L, new Match());
        reference.setSyncPaused(true);
        when(references.findByMatchId(10L)).thenReturn(Optional.of(reference));
        assertThat(service.synchronize(10L, author).outcome()).isEqualTo(MatchSyncOutcome.PAUSED);
        assertThat(service.synchronizeBatch(List.of(10L), author)).containsExactly(new MatchSyncResult(10L, MatchSyncOutcome.PAUSED));
        verifyNoInteractions(client, writer);
    }

    @Test
    void mixedBatchOnlyRequestsUnpausedFixturesAndPreservesReportOrder() {
        ExternalMatchReference reference = new ExternalMatchReference(FOOTBALL_DATA, 700L, new Match());
        reference.setSyncPaused(true);
        when(references.findByMatchId(10L)).thenReturn(Optional.of(reference));
        addSecondMapping();
        ExternalMatchData second = fixture(701L);
        when(client.fetchMatches(List.of(701L))).thenReturn(List.of(second));
        MatchSyncResult result = new MatchSyncResult(11L, MatchSyncOutcome.UPDATED);
        when(writer.write(11L, null, second, author)).thenReturn(result);
        assertThat(service.synchronizeBatch(List.of(10L, 11L), author)).containsExactly(
                new MatchSyncResult(10L, MatchSyncOutcome.PAUSED), result);
        verify(client).fetchMatches(List.of(701L));
        verifyNoMoreInteractions(client);
    }

    private void addSecondMapping() {
        when(references.findByMatchId(11L)).thenReturn(Optional.of(new ExternalMatchReference(FOOTBALL_DATA, 701L, new Match())));
    }

    @Test
    void automaticBatchUsesTheProviderWriterWithoutCreatingAnAdministratorIdentity() {
        ExternalMatchData incoming = fixture(700L);
        when(client.fetchMatches(List.of(700L))).thenReturn(List.of(incoming));
        MatchSyncResult expected = new MatchSyncResult(10L, MatchSyncOutcome.UPDATED);
        when(writer.writeAutomatic(10L, null, incoming)).thenReturn(expected);
        assertThat(service.synchronizeAutomaticBatch(List.of(10L))).containsExactly(expected);
        verify(writer).writeAutomatic(10L, null, incoming);
        verifyNoMoreInteractions(writer);
    }
}
