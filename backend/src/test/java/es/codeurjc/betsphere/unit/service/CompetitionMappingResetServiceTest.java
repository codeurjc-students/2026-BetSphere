package es.codeurjc.betsphere.unit.service;

import static es.codeurjc.betsphere.model.SportsDataProvider.FOOTBALL_DATA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.ExternalCompetitionReference;
import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.MatchScore;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.model.importing.MappingResetPreview;
import es.codeurjc.betsphere.repository.CompetitionRepository;
import es.codeurjc.betsphere.repository.ExternalCompetitionReferenceRepository;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;
import es.codeurjc.betsphere.repository.MatchRepository;
import es.codeurjc.betsphere.service.CompetitionMappingResetService;
import es.codeurjc.betsphere.service.MatchService;

class CompetitionMappingResetServiceTest {
    private final ExternalCompetitionReferenceRepository mappings = mock(ExternalCompetitionReferenceRepository.class);
    private final ExternalMatchReferenceRepository references = mock(ExternalMatchReferenceRepository.class);
    private final CompetitionRepository competitions = mock(CompetitionRepository.class);
    private final MatchRepository matches = mock(MatchRepository.class);
    private final MatchService matchService = mock(MatchService.class);
    private final CompetitionMappingResetService service = new CompetitionMappingResetService(mappings, references, competitions, matches, matchService);
    private Competition competition;
    private ExternalCompetitionReference mapping;
    private Match imported;
    private Match manual;
    private Team home;
    private Team away;

    @BeforeEach
    void setUp() {
        competition = new Competition(); competition.setId(10L); competition.setName("Bundesliga");
        home = team(20L, "Shared team"); away = team(21L, "Imported participant");
        Team other = team(22L, "Manual participant");
        competition.setTeams(new ArrayList<>(List.of(home, away, other)));
        mapping = new ExternalCompetitionReference(FOOTBALL_DATA, "SA", competition);
        ReflectionTestUtils.setField(mapping, "id", 7L);
        imported = fixture(100L, home, away); manual = fixture(101L, home, other);
        when(mappings.findByCompetitionId(10L)).thenReturn(Optional.of(mapping));
        when(mappings.findByCompetitionIdForUpdate(10L)).thenReturn(Optional.of(mapping));
        when(competitions.findByIdForUpdate(10L)).thenReturn(Optional.of(competition));
        when(matches.findByCompetitionId(10L)).thenReturn(List.of(imported, manual));
        when(matches.findByCompetitionIdForUpdate(10L)).thenReturn(List.of(imported, manual));
        when(references.findMatchIdsByCompetitionIdAndProvider(10L, FOOTBALL_DATA)).thenReturn(List.of(100L));
    }

    @Test
    void previewIdentifiesImportedMatchesAndOnlyMembershipsUnusedByRetainedMatchesWithoutWriting() {
        MappingResetPreview preview = service.preview(10L);
        assertThat(preview.importedMatchIds()).containsExactly(100L);
        assertThat(preview.detachableTeams()).containsOnlyKeys(21L);
        assertThat(preview.competitionCode()).isEqualTo("SA");
        assertThat(preview.confirmationToken()).hasSize(64);
        verifyNoInteractions(matchService);
        verify(mappings, never()).delete(any());
    }

    @Test
    void resetDeletesOnlyReferencedMatchesAndExplicitlySelectedMembershipsAndPreservesTheCompetition() {
        service.reset(10L, service.preview(10L).confirmationToken(), "SA", List.of(21L));
        verify(matchService).delete(100L);
        verify(matchService, never()).delete(101L);
        verify(mappings).delete(mapping);
        assertThat(competition.getTeams()).extracting(Team::getId).containsExactly(20L, 22L);
        verify(competitions, never()).delete(any());
        verify(matches).flush();
    }

    @Test
    void membershipsArePreservedByDefault() {
        service.reset(10L, service.preview(10L).confirmationToken(), "SA", null);
        assertThat(competition.getTeams()).hasSize(3);
    }

    @Test
    void unusedConnectionCanBeRemovedWithoutDeletingAnyMatches() {
        when(references.findMatchIdsByCompetitionIdAndProvider(10L, FOOTBALL_DATA)).thenReturn(List.of());
        service.reset(10L, service.preview(10L).confirmationToken(), "SA", List.of());
        verifyNoInteractions(matchService);
        verify(mappings).delete(mapping);
        assertThat(competition.getTeams()).hasSize(3);
    }

    @ParameterizedTest
    @ValueSource(longs = {20, 999})
    void protectedOrUnrelatedTeamsCannotBeDetached(long teamId) {
        assertThatThrownBy(() -> service.reset(10L, service.preview(10L).confirmationToken(), "SA", List.of(teamId)))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(matchService);
        verify(mappings, never()).delete(any());
    }

    @Test
    void changedImportSetRequiresANewPreviewBeforeAnyDeletion() {
        String confirmation = service.preview(10L).confirmationToken();
        when(references.findMatchIdsByCompetitionIdAndProvider(10L, FOOTBALL_DATA)).thenReturn(List.of(100L, 101L));
        assertStale(confirmation);
    }

    @Test
    void changesToMatchScoresOrOddsInvalidateThePreview() {
        String confirmation = service.preview(10L).confirmationToken();
        imported.setScore(MatchScore.totals(2, 1));
        imported.setHomeOdds(2.4);
        assertStale(confirmation);
    }

    @Test
    void aRecreatedConnectionWithTheSameCodeInvalidatesThePreview() {
        String confirmation = service.preview(10L).confirmationToken();
        ReflectionTestUtils.setField(mapping, "id", 8L);
        assertStale(confirmation);
    }

    @Test
    void changedMembershipsInvalidateThePreview() {
        String confirmation = service.preview(10L).confirmationToken();
        competition.getTeams().add(team(23L, "New member"));
        assertStale(confirmation);
    }

    @Test
    void typedConfirmationAndExistingMappingAreRequired() {
        assertThatThrownBy(() -> service.reset(10L, service.preview(10L).confirmationToken(), "BL1", List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.preview(99L)).isInstanceOf(java.util.NoSuchElementException.class);
        assertThatThrownBy(() -> service.reset(99L, "stale", "SA", List.of()))
                .isInstanceOf(java.util.NoSuchElementException.class);
        verifyNoInteractions(matchService);
    }

    private void assertStale(String confirmation) {
        assertThatThrownBy(() -> service.reset(10L, confirmation, "SA", List.of())).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("changed");
        verifyNoInteractions(matchService);
        verify(mappings, never()).delete(any());
    }

    private Team team(Long id, String name) {
        Team team = new Team(name, "Italy", null); team.setId(id); return team;
    }

    private Match fixture(Long id, Team home, Team away) {
        Match match = new Match(); match.setId(id); match.setCompetition(competition);
        match.setHomeTeamRef(home); match.setAwayTeamRef(away);
        match.setMatchDate(LocalDateTime.of(2026, 12, 1, 21, 0)); match.setGameStatus("SCHEDULED");
        return match;
    }
}
