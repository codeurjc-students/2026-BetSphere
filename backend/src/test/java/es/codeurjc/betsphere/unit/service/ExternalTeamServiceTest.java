package es.codeurjc.betsphere.unit.service;

import static es.codeurjc.betsphere.model.SportsDataProvider.FOOTBALL_DATA;
import static es.codeurjc.betsphere.model.importing.TeamResolutionStatus.CREATED;
import static es.codeurjc.betsphere.model.importing.TeamResolutionStatus.LINKED;
import static es.codeurjc.betsphere.model.importing.TeamResolutionStatus.REVIEW_REQUIRED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.ExternalCompetitionReference;
import es.codeurjc.betsphere.model.ExternalTeamReference;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.model.Sport;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.repository.ExternalCompetitionReferenceRepository;
import es.codeurjc.betsphere.repository.ExternalTeamReferenceRepository;
import es.codeurjc.betsphere.repository.TeamRepository;
import es.codeurjc.betsphere.service.ExternalTeamService;
import es.codeurjc.betsphere.model.importing.ExternalTeamData;
import es.codeurjc.betsphere.model.importing.TeamResolutionResult;

class ExternalTeamServiceTest {

    private final ExternalTeamReferenceRepository references = mock(ExternalTeamReferenceRepository.class);
    private final ExternalCompetitionReferenceRepository competitionReferences = mock(ExternalCompetitionReferenceRepository.class);
    private final TeamRepository teams = mock(TeamRepository.class);
    private final ExternalTeamService service = new ExternalTeamService(references, competitionReferences, teams);
    private Competition competition;

    @BeforeEach
    void configureFootballCompetition() {
        var sport = new Sport("Football", null);
        sport.setScoreRule(ScoreRule.FOOTBALL);
        competition = new Competition("La Liga", "Spain", sport, null);
        competition.setId(1L);
        when(competitionReferences.findByCompetitionId(1L))
                .thenReturn(Optional.of(new ExternalCompetitionReference(FOOTBALL_DATA, "PD", competition)));
    }

    @Test
    void existingIdentityWinsOverChangedProviderNamesAndKeepsCuratedData() {
        var team = team(10L, "Barcelona");
        team.setLogoUrl("/images/curated.png");
        team.setWins(7);
        when(references.findByProviderAndExternalId(FOOTBALL_DATA, "81"))
                .thenReturn(Optional.of(new ExternalTeamReference(FOOTBALL_DATA, "81", team)));

        var result = service.resolve(FOOTBALL_DATA, new ExternalTeamData("81", "New provider name", null, "Other country"), 1L);
        service.resolve(FOOTBALL_DATA, new ExternalTeamData("81", "Another name", null, null), 1L);

        assertThat(result.status()).isEqualTo(LINKED);
        assertThat(result.team()).isSameAs(team);
        assertThat(team.getName()).isEqualTo("Barcelona");
        assertThat(team.getCountry()).isEqualTo("Spain");
        assertThat(team.getLogoUrl()).isEqualTo("/images/curated.png");
        assertThat(team.getWins()).isEqualTo(7);
        assertThat(competition.getTeams()).containsExactly(team);
        verify(teams, never()).findAll();
        verify(teams, never()).save(any());
        verify(references, never()).saveAndFlush(any());
    }

    @Test
    void evenOneNameCandidateNeedsExplicitReviewWithoutWrites() {
        var team = team(10L, "Barcelona");
        when(teams.findAll()).thenReturn(List.of(team));

        var result = service.resolve(FOOTBALL_DATA, new ExternalTeamData("81", "FC BARCELONA", null, "Spain"), 1L);

        assertReviewWithoutWrites(result, team);
    }

    @Test
    void shortNameAccentsAndDottedClubAbbreviationsFindAllCandidates() {
        var first = team(10L, "Atlético Madrid");
        var second = team(11L, "Atletico Madrid C.F.");
        when(teams.findAll()).thenReturn(List.of(first, second, team(12L, "Real Madrid")));

        var result = service.resolve(FOOTBALL_DATA,
                new ExternalTeamData("78", "Club Atletico de Madrid", "Atletico Madrid", "Spain"), 1L);

        assertReviewWithoutWrites(result, first, second);
    }

    @Test
    void noCandidatesCreatesTheTeamAndItsReferenceInTheCompetition() {
        when(teams.findAll()).thenReturn(List.of(team(10L, "Barcelona")));
        when(teams.save(any())).thenAnswer(invocation -> {
            Team saved = invocation.getArgument(0);
            saved.setId(20L);
            return saved;
        });

        var result = service.resolve(FOOTBALL_DATA, new ExternalTeamData(" 95 ", "Valencia CF", "Valencia", "Spain"), 1L);

        assertThat(result.status()).isEqualTo(CREATED);
        assertThat(result.team().getName()).isEqualTo("Valencia CF");
        assertThat(result.team().getCountry()).isEqualTo("Spain");
        assertThat(result.team().getLogoUrl()).isNull();
        assertThat(competition.getTeams()).containsExactly(result.team());
        var reference = ArgumentCaptor.forClass(ExternalTeamReference.class);
        verify(references).saveAndFlush(reference.capture());
        assertThat(reference.getValue().getExternalId()).isEqualTo("95");
        assertThat(reference.getValue().getTeam()).isSameAs(result.team());
    }

    @Test
    void administratorCanLinkADifferentlyNamedLocalTeamWithoutChangingItsData() {
        var team = team(10L, "Local custom name");
        team.setLogoUrl("/images/curated.png");
        when(teams.findById(10L)).thenReturn(Optional.of(team));

        var result = service.linkExistingTeam(FOOTBALL_DATA, " 81 ", 10L, 1L);

        assertThat(result.status()).isEqualTo(LINKED);
        assertThat(result.team()).isSameAs(team);
        assertThat(team.getName()).isEqualTo("Local custom name");
        assertThat(team.getLogoUrl()).isEqualTo("/images/curated.png");
        assertThat(competition.getTeams()).containsExactly(team);
        verify(references).saveAndFlush(any(ExternalTeamReference.class));
        verify(teams, never()).save(any());
    }

    @Test
    void repeatingTheSameExplicitLinkDoesNotDuplicateTheReferenceOrMembership() {
        var team = team(10L, "Barcelona");
        competition.getTeams().add(team);
        when(teams.findById(10L)).thenReturn(Optional.of(team));
        when(references.findByProviderAndExternalId(FOOTBALL_DATA, "81"))
                .thenReturn(Optional.of(new ExternalTeamReference(FOOTBALL_DATA, "81", team)));

        service.linkExistingTeam(FOOTBALL_DATA, "81", 10L, 1L);

        assertThat(competition.getTeams()).containsExactly(team);
        verify(references, never()).saveAndFlush(any());
    }

    @Test
    void externalIdCannotBeReassignedToAnotherLocalTeam() {
        var original = team(10L, "Barcelona");
        when(teams.findById(11L)).thenReturn(Optional.of(team(11L, "Other club")));
        when(references.findByProviderAndExternalId(FOOTBALL_DATA, "81"))
                .thenReturn(Optional.of(new ExternalTeamReference(FOOTBALL_DATA, "81", original)));

        assertThatThrownBy(() -> service.linkExistingTeam(FOOTBALL_DATA, "81", 11L, 1L))
                .isInstanceOf(IllegalStateException.class);
        assertThat(competition.getTeams()).isEmpty();
        verify(references, never()).saveAndFlush(any());
    }

    @Test
    void localTeamCannotBeAssignedASecondIdFromTheSameProvider() {
        var team = team(10L, "Barcelona");
        when(teams.findById(10L)).thenReturn(Optional.of(team));
        when(references.findByProviderAndTeamId(FOOTBALL_DATA, 10L))
                .thenReturn(Optional.of(new ExternalTeamReference(FOOTBALL_DATA, "81", team)));

        assertThatThrownBy(() -> service.linkExistingTeam(FOOTBALL_DATA, "82", 10L, 1L))
                .isInstanceOf(IllegalStateException.class);
        assertThat(competition.getTeams()).isEmpty();
        verify(references, never()).saveAndFlush(any());
    }

    @Test
    void unknownCompetitionMappingIsRejectedBeforeCreatingTeams() {
        assertThatThrownBy(() -> service.resolve(FOOTBALL_DATA, new ExternalTeamData("81", "Barcelona", null, null), 99L))
                .isInstanceOf(NoSuchElementException.class);
        verify(teams, never()).save(any());
    }

    @Test
    void footballProviderCannotImportTeamsIntoAnotherSport() {
        competition.getSport().setScoreRule(ScoreRule.TENNIS);

        assertThatThrownBy(() -> service.resolve(FOOTBALL_DATA, new ExternalTeamData("81", "Barcelona", null, null), 1L))
                .isInstanceOf(IllegalArgumentException.class);
        verify(teams, never()).save(any());
    }

    @Test
    void unknownManualTargetIsRejectedWithoutSavingAReference() {
        assertThatThrownBy(() -> service.linkExistingTeam(FOOTBALL_DATA, "81", 99L, 1L))
                .isInstanceOf(NoSuchElementException.class);
        verify(references, never()).saveAndFlush(any());
    }

    private void assertReviewWithoutWrites(TeamResolutionResult result, Team... candidates) {
        assertThat(result.status()).isEqualTo(REVIEW_REQUIRED);
        assertThat(result.team()).isNull();
        assertThat(result.candidates()).containsExactly(candidates);
        assertThat(competition.getTeams()).isEmpty();
        verify(teams, never()).save(any());
        verify(references, never()).saveAndFlush(any());
    }

    private Team team(Long id, String name) {
        var team = new Team(name, "Spain", null);
        team.setId(id);
        return team;
    }
}
