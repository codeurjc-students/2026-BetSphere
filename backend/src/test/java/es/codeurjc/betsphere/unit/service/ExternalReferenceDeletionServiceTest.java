package es.codeurjc.betsphere.unit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.NoSuchElementException;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.repository.CompetitionRepository;
import es.codeurjc.betsphere.repository.ExternalCompetitionReferenceRepository;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;
import es.codeurjc.betsphere.repository.ExternalTeamReferenceRepository;
import es.codeurjc.betsphere.repository.MatchRepository;
import es.codeurjc.betsphere.repository.TeamRepository;
import es.codeurjc.betsphere.service.CompetitionService;
import es.codeurjc.betsphere.service.MatchService;
import es.codeurjc.betsphere.service.SportService;
import es.codeurjc.betsphere.service.TeamService;

class ExternalReferenceDeletionServiceTest {

    private final MatchRepository matches = mock(MatchRepository.class);
    private final TeamRepository teams = mock(TeamRepository.class);
    private final CompetitionRepository competitions = mock(CompetitionRepository.class);
    private final ExternalMatchReferenceRepository matchReferences = mock(ExternalMatchReferenceRepository.class);
    private final ExternalTeamReferenceRepository teamReferences = mock(ExternalTeamReferenceRepository.class);
    private final ExternalCompetitionReferenceRepository competitionReferences = mock(ExternalCompetitionReferenceRepository.class);
    private final MatchService matchService = new MatchService(matches, teams, competitions, Clock.systemUTC(), matchReferences, mock(es.codeurjc.betsphere.service.TeamStatisticsService.class));
    private final TeamService teamService = new TeamService(teams, matches, teamReferences, mock(es.codeurjc.betsphere.repository.TeamStatisticsRepository.class));
    private final CompetitionService competitionService = new CompetitionService(
            competitions, mock(SportService.class), teams, matches, competitionReferences, mock(es.codeurjc.betsphere.repository.TeamStatisticsRepository.class));

    @Test
    void matchReferenceIsRemovedBeforeItsMatchWithoutDeletingOtherResources() {
        Match match = new Match();
        when(matches.findByIdForUpdate(1L)).thenReturn(Optional.of(match));

        matchService.delete(1L);

        InOrder deletion = inOrder(matchReferences, matches);
        deletion.verify(matches).findByIdForUpdate(1L);
        deletion.verify(matchReferences).deleteByMatchId(1L);
        deletion.verify(matches).delete(match);
        verifyNoInteractions(teams, competitions, teamReferences, competitionReferences);
    }

    @Test
    void teamDeletionKeepsTheCompetitionAndOtherParticipants() {
        Team team = new Team();
        team.setId(2L);
        Team other = new Team();
        other.setId(3L);
        Competition competition = new Competition();
        competition.getTeams().add(team);
        competition.getTeams().add(other);
        team.getCompetitions().add(competition);
        when(teams.findById(2L)).thenReturn(Optional.of(team));

        teamService.delete(2L);

        InOrder deletion = inOrder(matches, teamReferences, teams);
        deletion.verify(teams).findById(2L);
        deletion.verify(matches).existsByHomeTeamRef_IdOrAwayTeamRef_Id(2L, 2L);
        deletion.verify(teamReferences).deleteByTeamId(2L);
        deletion.verify(teams).flush();
        deletion.verify(teams).delete(team);
        assertThat(competition.getTeams()).containsExactly(other);
        verifyNoInteractions(competitions, competitionReferences, matchReferences);
    }

    @Test
    void emptyCompetitionLosesOnlyItsOwnExternalReference() {
        Competition competition = new Competition();
        when(competitions.findById(4L)).thenReturn(Optional.of(competition));

        competitionService.delete(4L);

        InOrder deletion = inOrder(competitionReferences, competitions);
        deletion.verify(competitions).findById(4L);
        deletion.verify(competitionReferences).deleteByCompetitionId(4L);
        deletion.verify(competitions).delete(competition);
        assertThat(competition.getTeams()).isEmpty();
        verifyNoInteractions(teams, teamReferences, matchReferences);
    }

    @Test
    void competitionWithTeamsButNoMatchesKeepsItsExternalReferenceAndParticipants() {
        Competition competition = new Competition();
        Team team = new Team();
        competition.getTeams().add(team);
        when(competitions.findById(4L)).thenReturn(Optional.of(competition));

        assertThatThrownBy(() -> competitionService.delete(4L))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("has teams");

        assertThat(competition.getTeams()).containsExactly(team);
        verifyNoInteractions(competitionReferences, teams, teamReferences, matchReferences);
        verify(competitions, never()).delete(competition);
    }

    @Test
    void teamWithMatchesKeepsItsReferenceAndMembership() {
        Team team = new Team();
        team.setId(2L);
        Competition competition = new Competition();
        competition.getTeams().add(team);
        team.getCompetitions().add(competition);
        when(teams.findById(2L)).thenReturn(Optional.of(team));
        when(matches.existsByHomeTeamRef_IdOrAwayTeamRef_Id(2L, 2L)).thenReturn(true);

        assertThatThrownBy(() -> teamService.delete(2L)).isInstanceOf(IllegalStateException.class);

        assertThat(competition.getTeams()).containsExactly(team);
        verifyNoInteractions(teamReferences);
        verify(teams, never()).delete(team);
    }

    @Test
    void competitionWithMatchesKeepsItsExternalReference() {
        Competition competition = new Competition();
        competition.getMatches().add(new Match());
        when(competitions.findById(4L)).thenReturn(Optional.of(competition));

        assertThatThrownBy(() -> competitionService.delete(4L)).isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(competitionReferences);
        verify(competitions, never()).delete(competition);
    }

    @Test
    void unknownResourcesNeverTriggerReferenceCleanup() {
        assertThatThrownBy(() -> matchService.delete(99L)).isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> teamService.delete(99L)).isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> competitionService.delete(99L)).isInstanceOf(NoSuchElementException.class);

        verifyNoInteractions(matchReferences, teamReferences, competitionReferences);
    }

    @Test
    void failedMatchReferenceCleanupStopsParentDeletion() {
        Match match = new Match();
        when(matches.findByIdForUpdate(1L)).thenReturn(Optional.of(match));
        doThrow(new DataIntegrityViolationException("Failed reference deletion")).when(matchReferences).deleteByMatchId(1L);

        assertThatThrownBy(() -> matchService.delete(1L)).isInstanceOf(DataIntegrityViolationException.class);
        verify(matches, never()).delete(match);
    }

    @Test
    void failedTeamReferenceCleanupStopsParentDeletion() {
        Team team = new Team();
        when(teams.findById(2L)).thenReturn(Optional.of(team));
        doThrow(new DataIntegrityViolationException("Failed reference deletion")).when(teamReferences).deleteByTeamId(2L);

        assertThatThrownBy(() -> teamService.delete(2L)).isInstanceOf(DataIntegrityViolationException.class);
        verify(teams, never()).delete(team);
    }

    @Test
    void failedCompetitionReferenceCleanupStopsParentDeletion() {
        Competition competition = new Competition();
        when(competitions.findById(4L)).thenReturn(Optional.of(competition));
        doThrow(new DataIntegrityViolationException("Failed reference deletion"))
                .when(competitionReferences).deleteByCompetitionId(4L);

        assertThatThrownBy(() -> competitionService.delete(4L)).isInstanceOf(DataIntegrityViolationException.class);
        verify(competitions, never()).delete(competition);
    }
}
