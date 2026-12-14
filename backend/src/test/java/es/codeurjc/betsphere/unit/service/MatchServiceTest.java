package es.codeurjc.betsphere.unit.service;

import es.codeurjc.betsphere.service.MatchService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.User;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.mockito.Spy;
import es.codeurjc.betsphere.model.MatchScore;
import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.model.Sport;
import es.codeurjc.betsphere.repository.MatchRepository;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;

// Say to JUnit that we are going to isolate this with Mockito, without Spring
@ExtendWith(MockitoExtension.class)
public class MatchServiceTest {
    
    @Mock //we create a fake repository with Mock
    private MatchRepository matchRepository;

    @Mock
    private ExternalMatchReferenceRepository externalReferences;
    @Mock
    private es.codeurjc.betsphere.service.TeamStatisticsService statistics;

    @Spy
    private Clock clock = Clock.fixed(Instant.parse("2026-12-05T12:00:00Z"), ZoneOffset.UTC);

    private User administrator() {
        var author = new User();
        author.setId(1L);
        author.setUsername("admin");
        return author;
    }

    @InjectMocks
    private MatchService matchService;

    @Test
    void testGetMatches() {
        // Arrange (Setup the mock behavior)
        Match match1 = new Match("Real Madrid", "Barcelona", LocalDateTime.now(), 2.10, 3.40, 3.20, "SCHEDULED");
        Match match2 = new Match("Manchester City", "Arsenal", LocalDateTime.now(), 1.80, 3.50, 4.20, "SCHEDULED");
        List<Match> mockMatches = Arrays.asList(match1, match2);

        when(matchRepository.findAll()).thenReturn(mockMatches);

        List<Match> result = matchService.getAllMatches();

        // Assert (Verify the output)
        assertNotNull(result, "The returned list should not be null");
        assertEquals(2, result.size(), "The list should contain exactly 2 matches");
        assertEquals("Real Madrid", result.get(0).getHomeTeam(), "First match home team should match");
        assertEquals("Arsenal", result.get(1).getAwayTeam(), "Second match away team should match");

        // Verify the repository was called exactly once
        verify(matchRepository, times(1)).findAll();
    }

    @Test
    void preservesTheRequestedSecondPageAndItsMetadata() {
        var request = PageRequest.of(1, 1);
        var match = new Match("Arsenal", "Everton", LocalDateTime.now(), 2.0, 3.0, 4.0, "SCHEDULED");
        when(matchRepository.findAll(request)).thenReturn(
                new PageImpl<>(List.of(match), request, 2));

        var page = matchService.getAllMatches(request);

        assertEquals(List.of(match), page.getContent());
        assertEquals(1, page.getNumber());
        assertEquals(2, page.getTotalElements());
        verify(matchRepository).findAll(request);
    }

    @Test
    void rejectsAnUnknownMatch() {
        when(matchRepository.findById(99L)).thenReturn(Optional.empty());

        Assertions.assertThatThrownBy(() -> matchService.getMatch(99L))
                .isInstanceOf(NoSuchElementException.class)
                .hasMessage("Match not found");
    }

    @Test
    void blankFiltersUseTheUnfilteredPage() {
        var request = PageRequest.of(1, 10);
        var expected = new PageImpl<Match>(List.of(), request, 0);
        when(matchRepository.findAll(request)).thenReturn(expected);

        assertEquals(expected, matchService.searchMatches(" \t ", " ", request));
        assertEquals(expected, matchService.searchMatches(null, null, request));
        verify(matchRepository, times(2)).findAll(request);
        verify(matchRepository, Mockito.never()).search(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any());
    }

    @Test
    void trimsTheTeamQueryAndPreservesStatusAndPagination() {
        var request = PageRequest.of(1, 1);
        var match = new Match("Chelsea", "Arsenal", LocalDateTime.now(), 2.0, 3.0, 4.0, "FINISHED");
        var expected = new PageImpl<>(List.of(match), request, 2);
        when(matchRepository.search("cHeLsEa", "FINISHED", null, null, request)).thenReturn(expected);

        var result = matchService.searchMatches("  cHeLsEa  ", "FINISHED", request);

        assertEquals(expected, result);
        assertEquals(1, result.getNumber());
        assertEquals(2, result.getTotalElements());
        verify(matchRepository).search("cHeLsEa", "FINISHED", null, null, request);
    }

    @Test
    void scheduledSearchDoesNotHideOverdueMatches() {
        var request = PageRequest.of(0, 10);
        when(matchRepository.search(null, "SCHEDULED", null, null, request)).thenReturn(new PageImpl<>(List.of()));
        matchService.searchMatches(null, "SCHEDULED", request);
        verify(matchRepository).search(null, "SCHEDULED", null, null, request);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"SCHEDULED", "POSTPONED", "CANCELLED"})
    void rejectsScoreEditsOutsideLiveOrFinished(String status) {
        var match = new Match("Home", "Away", LocalDateTime.now(), 2.0, null, 2.0, status);
        when(matchRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(match));
        Assertions.assertThatThrownBy(() -> matchService.updateScore(1L, MatchScore.totals(1, 0), null, administrator()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("live or finished");
        assertNull(match.getScore());
        verify(matchRepository, Mockito.never()).save(match);
    }

    @Test
    void rejectsMatchWithMissingRelationshipIds() {
        var match = new Match("Real Madrid", "Barcelona", LocalDateTime.now(), 2.0, 3.0, 4.0, "SCHEDULED");

        Assertions.assertThatThrownBy(() -> matchService.create(match, administrator()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Home team, away team and competition IDs are required.");
        verify(matchRepository, Mockito.never()).save(match);
    }

    @Test
    void rejectedFinishDoesNotMutateTheLoadedMatch() {
        var sport = new Sport("Basketball", null);
        sport.setScoreRule(ScoreRule.BASKETBALL);
        var competition = new Competition("League", "Spain", sport, null);
        var match = new Match("Home", "Away", LocalDateTime.now(), 2.0, null, 2.0, "PLAYING");
        match.setCompetition(competition);
        match.setScore(MatchScore.totals(82, 82));
        when(matchRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(match));

        Assertions.assertThatThrownBy(() -> matchService.updateStatus(1L, "FINISHED", administrator()))
                .isInstanceOf(IllegalArgumentException.class);

        assertEquals("PLAYING", match.getGameStatus());
        assertNull(match.getFinishedAt());
        assertNull(match.getLastModifiedAt());
        verify(matchRepository, Mockito.never()).save(match);
    }

    @Test
    void matchKeepsItsTennisFormatWhenTheCompetitionDefaultChanges() {
        var sport = new Sport("Tennis", null);
        sport.setScoreRule(ScoreRule.TENNIS);
        var competition = new Competition("Tournament", "Spain", sport, null);
        competition.setDefaultBestOfSets(5);
        var match = new Match("Home", "Away", LocalDateTime.now(), 2.0, null, 2.0, "SCHEDULED");
        match.setCompetition(competition);
        when(matchRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(match));
        when(matchRepository.save(match)).thenReturn(match);

        matchService.updateStatus(1L, "PLAYING", administrator());
        competition.setDefaultBestOfSets(3);

        assertEquals("admin", match.getLastModifiedBy());
        assertEquals(1L, match.getLastModifiedById());
        assertEquals(LocalDateTime.of(2026, 12, 5, 12, 0), match.getLastModifiedAt());
        assertEquals(5, match.getBestOfSets());
        assertEquals(5, match.getEffectiveBestOfSets());
    }
    @Test
    void rejectsMutationWithoutAnIdentifiedAuthor() {
        Assertions.assertThatThrownBy(() -> matchService.updateStatus(1L, "PLAYING", null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("administrator");
        Assertions.assertThatThrownBy(() -> matchService.updateScore(1L, MatchScore.totals(1, 0), null, null))
                .isInstanceOf(IllegalArgumentException.class);
        Assertions.assertThatThrownBy(() -> matchService.create(new Match(), null))
                .isInstanceOf(IllegalArgumentException.class);
        Assertions.assertThatThrownBy(() -> matchService.update(1L, new Match(), null))
                .isInstanceOf(IllegalArgumentException.class);
        Mockito.verifyNoInteractions(matchRepository);
    }

}
