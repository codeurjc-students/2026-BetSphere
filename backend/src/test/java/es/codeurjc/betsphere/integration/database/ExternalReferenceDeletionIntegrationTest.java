package es.codeurjc.betsphere.integration.database;

import static es.codeurjc.betsphere.model.SportsDataProvider.FOOTBALL_DATA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.ExternalCompetitionReference;
import es.codeurjc.betsphere.model.ExternalMatchReference;
import es.codeurjc.betsphere.model.ExternalTeamReference;
import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.repository.CompetitionRepository;
import es.codeurjc.betsphere.repository.ExternalCompetitionReferenceRepository;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;
import es.codeurjc.betsphere.repository.ExternalTeamReferenceRepository;
import es.codeurjc.betsphere.repository.MatchRepository;
import es.codeurjc.betsphere.repository.SportRepository;
import es.codeurjc.betsphere.repository.TeamRepository;
import es.codeurjc.betsphere.service.CompetitionService;
import es.codeurjc.betsphere.service.MatchService;
import es.codeurjc.betsphere.service.TeamService;
import es.codeurjc.betsphere.support.MysqlTestConfiguration;
import jakarta.persistence.EntityManager;

@SpringBootTest
@Import(MysqlTestConfiguration.class)
@Transactional
class ExternalReferenceDeletionIntegrationTest {

    @Autowired private MatchService matchService;
    @Autowired private TeamService teamService;
    @Autowired private CompetitionService competitionService;
    @Autowired private es.codeurjc.betsphere.service.CompetitionMappingResetService mappingResets;
    @Autowired private MatchRepository matches;
    @Autowired private TeamRepository teams;
    @Autowired private CompetitionRepository competitions;
    @Autowired private SportRepository sports;
    @Autowired private ExternalMatchReferenceRepository matchReferences;
    @Autowired private ExternalTeamReferenceRepository teamReferences;
    @Autowired private ExternalCompetitionReferenceRepository competitionReferences;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactions;

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void deletingAnImportedMatchPreservesItsTeamsCompetitionAndTheirReferences(boolean reloadBeforeDeletion) {
        Match match = mappedMatch();
        Long matchId = match.getId();
        Long homeId = match.getHomeTeamRef().getId();
        Long awayId = match.getAwayTeamRef().getId();
        Long competitionId = match.getCompetition().getId();

        if (reloadBeforeDeletion) {
            flushAndClear();
        }
        ExternalMatchReference reference = matchReferences.findByMatchId(matchId).orElseThrow();
        assertThat(entityManager.contains(reference)).isTrue();

        matchService.delete(matchId);
        assertThat(entityManager.contains(reference)).isFalse();
        flushAndClear();

        assertThat(matches.findById(matchId)).isEmpty();
        assertThat(matchReferences.findByProviderAndExternalId(FOOTBALL_DATA, 99001L)).isEmpty();
        assertThat(teams.existsById(homeId)).isTrue();
        assertThat(teams.existsById(awayId)).isTrue();
        assertThat(competitions.existsById(competitionId)).isTrue();
        assertThat(competitionReferences.findByCompetitionId(competitionId)).isPresent();
        assertThat(teamReferences.findByProviderAndTeamId(FOOTBALL_DATA, homeId)).isPresent();
        assertThat(teamReferences.findByProviderAndTeamId(FOOTBALL_DATA, awayId)).isPresent();
    }

    @Test
    void deletingATeamWithoutMatchesRemovesItsReferenceAndAllMembershipsOnly() {
        Team team = mappedTeam("Deletion member QA", "99001");
        Long teamId = team.getId();
        Competition first = mappedCompetition("Deletion first league QA", "QA1");
        Competition second = mappedCompetition("Deletion second league QA", "QA2");
        first.getTeams().add(team);
        second.getTeams().add(team);
        Long firstId = first.getId();
        Long secondId = second.getId();
        flushAndClear();

        teamService.delete(teamId);
        flushAndClear();

        assertThat(teams.findById(teamId)).isEmpty();
        assertThat(teamReferences.findByProviderAndExternalId(FOOTBALL_DATA, "99001")).isEmpty();
        assertThat(competitions.findById(firstId).orElseThrow().getTeams()).isEmpty();
        assertThat(competitions.findById(secondId).orElseThrow().getTeams()).isEmpty();
        assertThat(competitionReferences.findByCompetitionId(firstId)).isPresent();
        assertThat(competitionReferences.findByCompetitionId(secondId)).isPresent();
    }

    @Test
    void deletingAnEmptyMappedCompetitionKeepsUnrelatedTeamsAndTheirReferences() {
        Competition competition = mappedCompetition("Deletion empty league QA", "QA1");
        Team team = mappedTeam("Deletion retained team QA", "99001");
        Long competitionId = competition.getId();
        Long teamId = team.getId();
        flushAndClear();

        competitionService.delete(competitionId);
        flushAndClear();

        assertThat(competitions.findById(competitionId)).isEmpty();
        assertThat(competitionReferences.findByCompetitionId(competitionId)).isEmpty();
        assertThat(teams.findById(teamId)).isPresent();
        assertThat(teamReferences.findByProviderAndExternalId(FOOTBALL_DATA, "99001")).isPresent();
    }

    @Test
    void competitionWithTeamsButNoMatchesCannotBeDeletedAndKeepsItsReference() {
        Competition competition = mappedCompetition("Deletion occupied league QA", "QA1");
        Team team = mappedTeam("Deletion occupied league team QA", "99001");
        competition.getTeams().add(team);
        Long competitionId = competition.getId();
        Long teamId = team.getId();
        flushAndClear();

        assertThatThrownBy(() -> competitionService.delete(competitionId))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("has teams");
        flushAndClear();

        Competition retained = competitions.findById(competitionId).orElseThrow();
        assertThat(retained.getMatches()).isEmpty();
        assertThat(retained.getTeams()).extracting(Team::getId).containsExactly(teamId);
        assertThat(competitionReferences.findByCompetitionId(competitionId)).isPresent();
        assertThat(teamReferences.findByProviderAndTeamId(FOOTBALL_DATA, teamId)).isPresent();
    }

    @Test
    void rejectedTeamDeletionKeepsItsReferenceAndMatch() {
        Match match = mappedMatch();
        Long matchId = match.getId();
        Long teamId = match.getHomeTeamRef().getId();
        flushAndClear();

        assertThatThrownBy(() -> teamService.delete(teamId)).isInstanceOf(IllegalStateException.class);
        flushAndClear();

        assertThat(teams.findById(teamId)).isPresent();
        assertThat(teamReferences.findByProviderAndTeamId(FOOTBALL_DATA, teamId)).isPresent();
        assertThat(matches.findById(matchId)).isPresent();
        assertThat(matchReferences.findByProviderAndExternalId(FOOTBALL_DATA, 99001L)).isPresent();
    }

    @Test
    void rejectedCompetitionDeletionKeepsItsReferenceAndMatch() {
        Match match = mappedMatch();
        Long competitionId = match.getCompetition().getId();
        Long matchId = match.getId();
        flushAndClear();

        assertThatThrownBy(() -> competitionService.delete(competitionId)).isInstanceOf(IllegalStateException.class);
        flushAndClear();

        assertThat(competitionReferences.findByCompetitionId(competitionId)).isPresent();
        assertThat(matches.findById(matchId)).isPresent();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rollbackRestoresBothTheTeamAndItsExternalReference() {
        TransactionTemplate transaction = new TransactionTemplate(transactions);
        Long teamId = transaction.execute(status -> mappedTeam("Deletion rollback QA", "99001").getId());
        try {
            assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                teamService.delete(teamId);
                entityManager.flush();
                throw new IllegalStateException("Simulated transaction failure");
            })).isInstanceOf(IllegalStateException.class).hasMessage("Simulated transaction failure");

            assertThat(teams.findById(teamId)).isPresent();
            assertThat(teamReferences.findByProviderAndExternalId(FOOTBALL_DATA, "99001")).isPresent();
        } finally {
            transaction.executeWithoutResult(status -> teamService.delete(teamId));
        }
    }

    private Match mappedMatch() {
        Competition competition = mappedCompetition("Deletion fixture league QA", "QA1");
        Team home = mappedTeam("Deletion fixture home QA", "99001");
        Team away = mappedTeam("Deletion fixture away QA", "99002");
        competition.getTeams().add(home);
        competition.getTeams().add(away);
        Match match = new Match(home.getName(), away.getName(), LocalDateTime.of(2026, 12, 20, 20, 0),
                null, null, null, "SCHEDULED");
        match.setCompetition(competition);
        match.setHomeTeamRef(home);
        match.setAwayTeamRef(away);
        matches.save(match);
        matchReferences.saveAndFlush(new ExternalMatchReference(FOOTBALL_DATA, 99001L, match));
        return match;
    }

    @Test
    void connectionCleanupPreservesManualMatchesSharedTeamsAndOtherCompetitionReferences() {
        Match imported = mappedMatch();
        Competition competition = imported.getCompetition();
        Team home = imported.getHomeTeamRef();
        Team away = imported.getAwayTeamRef();
        Team manualTeam = mappedTeam("Reset manual participant QA", "99003");
        competition.getTeams().add(manualTeam);
        Match manual = saveFixture(competition, home, manualTeam);
        Competition other = mappedCompetition("Reset other league QA", "QA2");
        other.getTeams().add(away); other.getTeams().add(manualTeam);
        Match otherImported = saveFixture(other, away, manualTeam);
        matchReferences.saveAndFlush(new ExternalMatchReference(FOOTBALL_DATA, 99002L, otherImported));
        Long competitionId = competition.getId(); Long otherId = other.getId();
        Long importedId = imported.getId(); Long manualId = manual.getId(); Long awayId = away.getId();
        flushAndClear();

        es.codeurjc.betsphere.model.importing.MappingResetPreview preview = mappingResets.preview(competitionId);
        assertThat(preview.importedMatchIds()).containsExactly(importedId);
        assertThat(preview.detachableTeams()).containsOnlyKeys(awayId);
        mappingResets.reset(competitionId, preview.confirmationToken(), "QA1", java.util.List.of(awayId));
        flushAndClear();

        assertThat(matches.findById(importedId)).isEmpty();
        assertThat(matches.findById(manualId)).isPresent();
        assertThat(matchReferences.findByProviderAndExternalId(FOOTBALL_DATA, 99001L)).isEmpty();
        assertThat(matchReferences.findByProviderAndExternalId(FOOTBALL_DATA, 99002L)).isPresent();
        assertThat(competitionReferences.findByCompetitionId(competitionId)).isEmpty();
        assertThat(competitionReferences.findByCompetitionId(otherId)).isPresent();
        assertThat(competitions.findById(competitionId).orElseThrow().getTeams()).extracting(Team::getId).doesNotContain(awayId);
        assertThat(competitions.findById(otherId).orElseThrow().getTeams()).extracting(Team::getId).contains(awayId);
        assertThat(teams.findById(awayId)).isPresent();
        assertThat(teamReferences.findByProviderAndTeamId(FOOTBALL_DATA, awayId)).isPresent();
    }

    @Test
    void aNewManualFixtureInvalidatesTheCleanupBeforeAnyDeletion() {
        Match imported = mappedMatch();
        Long competitionId = imported.getCompetition().getId();
        es.codeurjc.betsphere.model.importing.MappingResetPreview preview = mappingResets.preview(competitionId);
        saveFixture(imported.getCompetition(), imported.getHomeTeamRef(), imported.getAwayTeamRef());
        entityManager.flush();
        assertThatThrownBy(() -> mappingResets.reset(competitionId, preview.confirmationToken(), "QA1", java.util.List.of()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("changed");
        assertThat(matches.findById(imported.getId())).isPresent();
        assertThat(competitionReferences.findByCompetitionId(competitionId)).isPresent();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rollbackRestoresTheWholeConnectionCleanup() {
        TransactionTemplate transaction = new TransactionTemplate(transactions);
        Match imported = transaction.execute(status -> mappedMatch());
        Long matchId = imported.getId(); Long competitionId = imported.getCompetition().getId();
        Long homeId = imported.getHomeTeamRef().getId(); Long awayId = imported.getAwayTeamRef().getId();
        try {
            assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
                es.codeurjc.betsphere.model.importing.MappingResetPreview preview = mappingResets.preview(competitionId);
                mappingResets.reset(competitionId, preview.confirmationToken(), "QA1", java.util.List.of(homeId, awayId));
                entityManager.flush();
                throw new IllegalStateException("Simulated cleanup failure");
            })).isInstanceOf(IllegalStateException.class).hasMessage("Simulated cleanup failure");
            assertThat(matches.findById(matchId)).isPresent();
            assertThat(matchReferences.findByMatchId(matchId)).isPresent();
            assertThat(competitionReferences.findByCompetitionId(competitionId)).isPresent();
            assertThat(competitions.findById(competitionId).orElseThrow().getTeams()).extracting(Team::getId).contains(homeId, awayId);
        } finally {
            transaction.executeWithoutResult(status -> {
                matchService.delete(matchId);
                teamService.delete(homeId); teamService.delete(awayId);
                competitionService.delete(competitionId);
            });
        }
    }

    private Match saveFixture(Competition competition, Team home, Team away) {
        Match match = new Match(home.getName(), away.getName(), LocalDateTime.of(2026, 12, 21, 20, 0), null, null, null, "SCHEDULED");
        match.setCompetition(competition); match.setHomeTeamRef(home); match.setAwayTeamRef(away);
        return matches.saveAndFlush(match);
    }

    private Competition mappedCompetition(String name, String code) {
        Competition competition = competitions.save(new Competition(name, "Spain",
                sports.findByName("Football").orElseThrow(), null));
        competitionReferences.saveAndFlush(new ExternalCompetitionReference(FOOTBALL_DATA, code, competition));
        return competition;
    }

    private Team mappedTeam(String name, String externalId) {
        Team team = teams.save(new Team(name, "Spain", null));
        teamReferences.saveAndFlush(new ExternalTeamReference(FOOTBALL_DATA, externalId, team));
        return team;
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
