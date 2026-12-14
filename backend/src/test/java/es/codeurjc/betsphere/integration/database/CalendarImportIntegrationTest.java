package es.codeurjc.betsphere.integration.database;

import static es.codeurjc.betsphere.model.SportsDataProvider.FOOTBALL_DATA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.ExternalCompetitionReference;
import es.codeurjc.betsphere.model.ExternalMatchReference;
import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.model.User;
import es.codeurjc.betsphere.model.importing.CalendarImportIssueReason;
import es.codeurjc.betsphere.model.importing.CalendarImportResult;
import es.codeurjc.betsphere.model.importing.ExternalMatchData;
import es.codeurjc.betsphere.model.importing.ExternalMatchStatus;
import es.codeurjc.betsphere.model.importing.ExternalTeamData;
import es.codeurjc.betsphere.repository.CompetitionRepository;
import es.codeurjc.betsphere.repository.ExternalCompetitionReferenceRepository;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;
import es.codeurjc.betsphere.repository.ExternalTeamReferenceRepository;
import es.codeurjc.betsphere.repository.MatchRepository;
import es.codeurjc.betsphere.repository.SportRepository;
import es.codeurjc.betsphere.repository.TeamRepository;
import es.codeurjc.betsphere.service.CalendarImportWriter;
import es.codeurjc.betsphere.service.MatchService;
import es.codeurjc.betsphere.support.MysqlTestConfiguration;
import jakarta.persistence.EntityManager;

@SpringBootTest
@Import(MysqlTestConfiguration.class)
@Transactional
class CalendarImportIntegrationTest {

    @Autowired private CalendarImportWriter writer;
    @Autowired private CompetitionRepository competitions;
    @Autowired private SportRepository sports;
    @Autowired private TeamRepository teams;
    @Autowired private MatchRepository matches;
    @Autowired private ExternalCompetitionReferenceRepository competitionReferences;
    @Autowired private ExternalMatchReferenceRepository matchReferences;
    @Autowired private ExternalTeamReferenceRepository teamReferences;
    @Autowired private PlatformTransactionManager transactions;
    @Autowired private EntityManager entityManager;
    @MockitoSpyBean private MatchService matchService;
    @Autowired private es.codeurjc.betsphere.service.MatchSyncWriter syncWriter;
    @Autowired private es.codeurjc.betsphere.service.MatchSyncControlService syncControls;
    @Autowired private es.codeurjc.betsphere.service.TeamStatisticsService statistics;

    @Test
    void reimportRecoversLegacySeasonWithoutOverwritingAManualFinalResultAndCountsItOnce() {
        ExternalCompetitionReference mapping = mapping("Statistics recovery QA");
        Long league = mapping.getCompetition().getId(), mappingId = mapping.getId();
        ExternalMatchData scheduled = fixture("Statistics recovery home QA", "Statistics recovery away QA");
        writer.write(league, mappingId, 2026, List.of(scheduled), author(1L));
        entityManager.flush(); entityManager.clear();
        Match match = matchReferences.findByProviderAndExternalId(FOOTBALL_DATA, scheduled.externalId()).orElseThrow().getMatch();
        Long id = match.getId(), teamId = match.getHomeTeamRef().getId();
        match.setSeason(null);
        matchService.updateStatus(id, "PLAYING", author(2L));
        matchService.updateScore(id, es.codeurjc.betsphere.model.MatchScore.totals(3, 2), null, author(2L));
        matchService.updateStatus(id, "FINISHED", author(2L));
        LocalDateTime modification = match.getLastModifiedAt();
        entityManager.flush(); entityManager.clear();
        ExternalMatchData finished = new ExternalMatchData(scheduled.externalId(), "PD", 2026, scheduled.kickoff(),
                ExternalMatchStatus.FINISHED, scheduled.homeTeam(), scheduled.awayTeam(), 2, 1);
        for (int attempt = 0; attempt < 2; attempt++) {
            assertThat(writer.write(league, mappingId, 2026, List.of(finished), author(3L)).pending().getFirst().reason())
                    .isEqualTo(CalendarImportIssueReason.PROTECTED_MATCH);
            entityManager.flush(); entityManager.clear();
            Match saved = matches.findById(id).orElseThrow();
            assertThat(saved.getSeason()).isEqualTo(2026);
            assertThat(saved.getLastModifiedAt()).isEqualTo(modification);
            assertThat(saved.getLastModifiedById()).isEqualTo(2L);
            assertThat(statistics.find(teamId, league, 2026).getGoalsFor()).isEqualTo(3);
            assertThat(statistics.find(teamId, league, 2026).getTotalMatches()).isEqualTo(1);
        }
    }

    @Test
    void persistedPauseProtectsManualScoreAfterReloadAndExplicitResumeEnablesUpdates() {
        ExternalCompetitionReference mapping = mapping("Sync pause QA");
        ExternalMatchData scheduled = fixture("Sync pause home QA", "Sync pause away QA");
        writer.write(mapping.getCompetition().getId(), mapping.getId(), 2026, List.of(scheduled), author(1L));
        entityManager.flush();
        entityManager.clear();
        ExternalMatchReference reference = matchReferences.findByProviderAndExternalId(FOOTBALL_DATA, scheduled.externalId()).orElseThrow();
        Long matchId = reference.getMatch().getId();
        Long referenceId = reference.getId();
        syncControls.setPaused(matchId, true);
        matchService.updateStatus(matchId, "PLAYING", author(2L));
        matchService.updateScore(matchId, es.codeurjc.betsphere.model.MatchScore.totals(3, 2), null, author(2L));
        entityManager.flush();
        entityManager.clear();

        assertThat(syncControls.getControl(matchId).paused()).isTrue();
        ExternalMatchData finished = new ExternalMatchData(scheduled.externalId(), "PD", 2026, scheduled.kickoff(),
                ExternalMatchStatus.FINISHED, scheduled.homeTeam(), scheduled.awayTeam(), 2, 1);
        assertThat(syncWriter.write(matchId, referenceId, finished, author(3L)).outcome())
                .isEqualTo(es.codeurjc.betsphere.model.importing.MatchSyncOutcome.PAUSED);
        entityManager.flush();
        entityManager.clear();
        assertThat(matches.findById(matchId).orElseThrow().getScore())
                .isEqualTo(es.codeurjc.betsphere.model.MatchScore.totals(3, 2));
        syncControls.setPaused(matchId, false);
        entityManager.flush();
        entityManager.clear();
        assertThat(syncControls.getControl(matchId).paused()).isFalse();
        assertThat(syncWriter.write(matchId, referenceId, finished, author(3L)).outcome())
                .isEqualTo(es.codeurjc.betsphere.model.importing.MatchSyncOutcome.UPDATED);
        entityManager.flush();
        entityManager.clear();
        assertThat(matches.findById(matchId).orElseThrow().getGameStatus()).isEqualTo("FINISHED");
    }

    @Test
    void synchronizedResultPersistsOnTheImportedMatchAndRepeatedDataDoesNotChangeItsAuthor() {
        ExternalCompetitionReference mapping = mapping("Sync identity QA");
        ExternalMatchData scheduled = fixture("Sync home QA", "Sync away QA");
        writer.write(mapping.getCompetition().getId(), mapping.getId(), 2026, List.of(scheduled), author(1L));
        entityManager.flush();
        entityManager.clear();
        ExternalMatchReference reference = matchReferences.findByProviderAndExternalId(FOOTBALL_DATA, scheduled.externalId()).orElseThrow();
        Long matchId = reference.getMatch().getId();
        Long referenceId = reference.getId();
        long count = matches.count();
        ExternalMatchData finished = new ExternalMatchData(scheduled.externalId(), "PD", 2026, scheduled.kickoff(),
                ExternalMatchStatus.FINISHED, scheduled.homeTeam(), scheduled.awayTeam(), 2, 1);

        assertThat(syncWriter.write(matchId, referenceId, finished, author(2L)).outcome())
                .isEqualTo(es.codeurjc.betsphere.model.importing.MatchSyncOutcome.UPDATED);
        entityManager.flush();
        entityManager.clear();
        Match stored = matches.findById(matchId).orElseThrow();
        assertThat(stored.getGameStatus()).isEqualTo("FINISHED");
        assertThat(stored.getScore()).isEqualTo(es.codeurjc.betsphere.model.MatchScore.totals(2, 1));
        assertThat(stored.getLastModifiedById()).isEqualTo(2L);
        assertThat(stored.getFinishedAt()).isNotNull();
        assertThat(statistics.find(stored.getHomeTeamRef().getId(), stored.getCompetition().getId(), 2026).getGoalsFor()).isEqualTo(2);
        assertThat(statistics.find(stored.getAwayTeamRef().getId(), stored.getCompetition().getId(), 2026).getLosses()).isEqualTo(1);
        assertThat(matches.count()).isEqualTo(count);
        assertThat(matchReferences.findByMatchId(matchId).orElseThrow().getId()).isEqualTo(referenceId);
        assertThat(matchReferences.findByMatchId(matchId).orElseThrow().getLastSuccessfulSyncAt()).isNotNull();
        assertThat(syncWriter.write(matchId, referenceId, finished, author(3L)).outcome())
                .isEqualTo(es.codeurjc.betsphere.model.importing.MatchSyncOutcome.UNCHANGED);
        entityManager.flush();
        entityManager.clear();
        assertThat(matches.findById(matchId).orElseThrow().getLastModifiedById()).isEqualTo(2L);
    }

    @Test
    void repeatedCalendarAndChangedKickoffKeepTheSameLocalIdentitiesAndOdds() {
        ExternalCompetitionReference mapping = mapping("Calendar identity QA");
        Long competitionId = mapping.getCompetition().getId();
        Long mappingId = mapping.getId();
        ExternalMatchData fixture = fixture("Imported home calendar QA", "Imported away calendar QA");
        long matchCount = matches.count();

        assertThat(writer.write(competitionId, mappingId, 2026, List.of(fixture), author(1L)).created()).isEqualTo(1);
        entityManager.flush();
        entityManager.clear();
        Match first = matchReferences.findByProviderAndExternalId(FOOTBALL_DATA, fixture.externalId()).orElseThrow().getMatch();
        Long matchId = first.getId();
        Long homeId = first.getHomeTeamRef().getId();
        Long awayId = first.getAwayTeamRef().getId();
        LocalDateTime modification = first.getLastModifiedAt();
        first.setHomeOdds(2.4);
        first.setDrawOdds(3.2);
        first.setAwayOdds(4.1);
        entityManager.flush();
        entityManager.clear();

        CalendarImportResult repeated = writer.write(competitionId, mappingId, 2026, List.of(fixture), author(2L));
        assertThat(repeated.unchanged()).isEqualTo(1);
        entityManager.flush();
        entityManager.clear();
        assertThat(matches.findById(matchId).orElseThrow().getLastModifiedAt()).isEqualTo(modification);

        ExternalMatchData moved = new ExternalMatchData(fixture.externalId(), "PD", 2026,
                fixture.kickoff().plusSeconds(86400), fixture.status(),
                new ExternalTeamData("701", "Provider renamed home QA", null, null), fixture.awayTeam(), null, null);
        CalendarImportResult updated = writer.write(competitionId, mappingId, 2026, List.of(moved), author(2L));
        entityManager.flush();
        entityManager.clear();

        assertThat(updated.updated()).isEqualTo(1);
        Match saved = matchReferences.findByProviderAndExternalId(FOOTBALL_DATA, fixture.externalId()).orElseThrow().getMatch();
        assertThat(saved.getId()).isEqualTo(matchId);
        assertThat(saved.getHomeTeamRef().getId()).isEqualTo(homeId);
        assertThat(saved.getAwayTeamRef().getId()).isEqualTo(awayId);
        assertThat(saved.getHomeTeam()).isEqualTo("Imported home calendar QA");
        assertThat(saved.getMatchDate()).isEqualTo(LocalDateTime.of(2026, 12, 5, 21, 0));
        assertThat(saved.getHomeOdds()).isEqualTo(2.4);
        assertThat(saved.getDrawOdds()).isEqualTo(3.2);
        assertThat(saved.getAwayOdds()).isEqualTo(4.1);
        assertThat(saved.getLastModifiedById()).isEqualTo(2L);
        assertThat(matches.count()).isEqualTo(matchCount + 1);
        assertThat(competitions.findById(competitionId).orElseThrow().getTeams())
                .extracting(Team::getId).containsExactlyInAnyOrder(homeId, awayId);
    }

    @Test
    void unresolvedParticipantPreventsFixtureCreationAndReturnsItsCandidates() {
        ExternalCompetitionReference mapping = mapping("Calendar review QA");
        Team candidate = teams.save(new Team("Existing calendar home QA", "Spain", null));
        long count = matches.count();

        CalendarImportResult result = writer.write(mapping.getCompetition().getId(), mapping.getId(), 2026,
                List.of(fixture("Existing calendar home QA FC", "New calendar away QA")), author(1L));
        entityManager.flush();
        entityManager.clear();

        assertThat(result.created()).isZero();
        assertThat(result.pending().getFirst().reason()).isEqualTo(CalendarImportIssueReason.TEAM_REVIEW_REQUIRED);
        assertThat(result.pending().getFirst().teams().getFirst().candidateTeamIds()).containsExactly(candidate.getId());
        assertThat(matches.count()).isEqualTo(count);
        assertThat(matchReferences.findByProviderAndExternalId(FOOTBALL_DATA, 70001L)).isEmpty();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void unexpectedFailureRollsBackNewTeamsReferencesAndMemberships() {
        TransactionTemplate transaction = new TransactionTemplate(transactions);
        ExternalCompetitionReference mapping = transaction.execute(status -> mapping("Calendar rollback QA"));
        Long competitionId = mapping.getCompetition().getId();
        Long mappingId = mapping.getId();
        long teamCount = teams.count();
        long referenceCount = teamReferences.count();
        long matchCount = matches.count();
        doThrow(new IllegalStateException("Simulated domain failure"))
                .when(matchService).create(any(Match.class), any(User.class));
        try {
            assertThatThrownBy(() -> writer.write(competitionId, mappingId, 2026,
                    List.of(fixture("Rollback calendar home QA", "Rollback calendar away QA")), author(1L)))
                    .isInstanceOf(IllegalStateException.class).hasMessage("Simulated domain failure");

            assertThat(teams.count()).isEqualTo(teamCount);
            assertThat(teamReferences.count()).isEqualTo(referenceCount);
            assertThat(matches.count()).isEqualTo(matchCount);
            transaction.executeWithoutResult(status -> assertThat(
                    competitions.findById(competitionId).orElseThrow().getTeams()).isEmpty());
        } finally {
            transaction.executeWithoutResult(status -> {
                competitionReferences.deleteById(mappingId);
                competitionReferences.flush();
                competitions.deleteById(competitionId);
            });
        }
    }

    private ExternalCompetitionReference mapping(String name) {
        Competition competition = competitions.save(new Competition(name, "Spain",
                sports.findByName("Football").orElseThrow(), null));
        return competitionReferences.saveAndFlush(new ExternalCompetitionReference(FOOTBALL_DATA, "PD", competition));
    }

    private ExternalMatchData fixture(String homeName, String awayName) {
        return new ExternalMatchData(70001L, "PD", 2026, Instant.parse("2026-12-04T20:00:00Z"),
                ExternalMatchStatus.SCHEDULED, new ExternalTeamData("701", homeName, null, null),
                new ExternalTeamData("702", awayName, null, null), null, null);
    }

    private User author(Long id) {
        User user = new User();
        user.setId(id);
        user.setUsername("import-admin-" + id);
        return user;
    }
}
