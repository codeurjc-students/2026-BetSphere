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

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.ExternalCompetitionReference;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.model.Sport;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.model.importing.CompetitionMappingResult;
import es.codeurjc.betsphere.model.importing.TeamResolutionResult;
import es.codeurjc.betsphere.model.importing.TeamResolutionStatus;
import es.codeurjc.betsphere.repository.CompetitionRepository;
import es.codeurjc.betsphere.repository.ExternalCompetitionReferenceRepository;
import es.codeurjc.betsphere.service.CompetitionImportService;
import es.codeurjc.betsphere.service.ExternalTeamService;

class CompetitionImportServiceTest {

    private final CompetitionRepository competitions = mock(CompetitionRepository.class);
    private final ExternalCompetitionReferenceRepository mappings = mock(ExternalCompetitionReferenceRepository.class);
    private final ExternalTeamService teams = mock(ExternalTeamService.class);
    private final CompetitionImportService service = new CompetitionImportService(competitions, mappings, teams);
    private Competition competition;

    @BeforeEach
    void setUp() {
        Sport football = new Sport("Football", null);
        football.setScoreRule(ScoreRule.FOOTBALL);
        competition = new Competition("La Liga", "Spain", football, null);
        competition.setId(10L);
        when(competitions.findByIdForUpdate(10L)).thenReturn(Optional.of(competition));
    }

    @Test
    void createsANormalizedMappingWithoutChangingTheCatalogue() {
        CompetitionMappingResult result = service.configureMapping(10L, FOOTBALL_DATA, " pd ");

        assertThat(result.created()).isTrue();
        assertThat(result.competitionCode()).isEqualTo("PD");
        ArgumentCaptor<ExternalCompetitionReference> saved = ArgumentCaptor.forClass(ExternalCompetitionReference.class);
        verify(mappings).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getCompetition()).isSameAs(competition);
        assertThat(competition.getName()).isEqualTo("La Liga");
    }

    @Test
    void repeatingTheSameMappingDoesNotWriteAnotherReference() {
        when(mappings.findByCompetitionId(10L))
                .thenReturn(Optional.of(new ExternalCompetitionReference(FOOTBALL_DATA, "PD", competition)));

        assertThat(service.configureMapping(10L, FOOTBALL_DATA, "pd").created()).isFalse();
        verify(mappings, never()).saveAndFlush(any());
    }

    @Test
    void existingMappingCannotBeReassigned() {
        when(mappings.findByCompetitionId(10L))
                .thenReturn(Optional.of(new ExternalCompetitionReference(FOOTBALL_DATA, "PD", competition)));

        assertThatThrownBy(() -> service.configureMapping(10L, FOOTBALL_DATA, "PL"))
                .isInstanceOf(IllegalStateException.class);
        verify(mappings, never()).saveAndFlush(any());
    }

    @Test
    void oneProviderCompetitionCannotBeMappedToAnotherLocalCompetition() {
        Competition other = new Competition();
        other.setId(11L);
        when(mappings.findByProviderAndCompetitionCode(FOOTBALL_DATA, "PD"))
                .thenReturn(Optional.of(new ExternalCompetitionReference(FOOTBALL_DATA, "PD", other)));

        assertThatThrownBy(() -> service.configureMapping(10L, FOOTBALL_DATA, "PD"))
                .isInstanceOf(IllegalStateException.class);
        verify(mappings, never()).saveAndFlush(any());
    }

    @Test
    void invalidConfigurationIsRejectedBeforeWriting() {
        assertThatThrownBy(() -> service.configureMapping(10L, null, "PD")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.configureMapping(10L, FOOTBALL_DATA, "PD/../../users"))
                .isInstanceOf(IllegalArgumentException.class);
        competition.getSport().setScoreRule(ScoreRule.TENNIS);
        assertThatThrownBy(() -> service.configureMapping(10L, FOOTBALL_DATA, "PD"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(mappings, never()).saveAndFlush(any());
    }

    @Test
    void missingCompetitionOrMappingReturnsANotFoundFailure() {
        assertThatThrownBy(() -> service.configureMapping(99L, FOOTBALL_DATA, "PD"))
                .isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> service.getMapping(99L)).isInstanceOf(NoSuchElementException.class);
        verifyNoInteractions(teams);
    }

    @Test
    void explicitTeamLinkUsesTheProviderFromTheCompetitionMapping() {
        when(mappings.findByCompetitionIdForUpdate(10L))
                .thenReturn(Optional.of(new ExternalCompetitionReference(FOOTBALL_DATA, "PD", competition)));
        TeamResolutionResult expected = new TeamResolutionResult(TeamResolutionStatus.LINKED, new Team(), List.of());
        when(teams.linkExistingTeam(FOOTBALL_DATA, "81", 20L, 10L)).thenReturn(expected);

        assertThat(service.linkExistingTeam(10L, "81", 20L)).isSameAs(expected);
        verify(teams).linkExistingTeam(FOOTBALL_DATA, "81", 20L, 10L);
    }
}
