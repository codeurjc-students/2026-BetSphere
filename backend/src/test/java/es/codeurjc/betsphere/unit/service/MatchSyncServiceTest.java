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
}
