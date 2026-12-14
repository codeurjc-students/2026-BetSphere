package es.codeurjc.betsphere.integration.database;

import static org.assertj.core.api.Assertions.*;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import es.codeurjc.betsphere.model.StatisticsBackfillResult;

import es.codeurjc.betsphere.model.*;
import es.codeurjc.betsphere.repository.*;
import es.codeurjc.betsphere.service.*;
import es.codeurjc.betsphere.support.MysqlTestConfiguration;
import jakarta.persistence.EntityManager;

@SpringBootTest
@Import(MysqlTestConfiguration.class)
@Transactional
class TeamStatisticsIntegrationTest {
    @Autowired TeamRepository teams;
    @Autowired CompetitionRepository competitions;
    @Autowired SportRepository sports;
    @Autowired MatchRepository matches;
    @Autowired TeamStatisticsRepository summaries;
    @Autowired MatchService domain;
    @Autowired TeamStatisticsService statistics;
    @Autowired EntityManager em;
    @Autowired PlatformTransactionManager transactions;

    private User author() { User user = new User(); user.setId(1L); user.setUsername("statistics-admin"); return user; }
    private Competition scope() {
        String suffix = UUID.randomUUID().toString();
        Team home = teams.save(new Team("Stats home " + suffix, "Spain", null));
        Team away = teams.save(new Team("Stats away " + suffix, "Spain", null));
        Competition competition = new Competition("Stats league " + suffix, "Spain", sports.findByName("Football").orElseThrow(), null);
        competition.getTeams().addAll(List.of(home, away));
        return competitions.saveAndFlush(competition);
    }
    private Match fixture(Competition competition, Integer season, String status, Integer homeGoals, Integer awayGoals) {
        Match match = new Match("Home", "Away", LocalDateTime.of(2026, 12, 1, 21, 0), null, null, null, status);
        match.setCompetition(competition); match.setHomeTeamRef(competition.getTeams().get(0)); match.setAwayTeamRef(competition.getTeams().get(1));
        match.setSeason(season);
        if (homeGoals != null) match.setScore(MatchScore.totals(homeGoals, awayGoals));
        return match;
    }

    @Test
    void finalResultsCorrectionsRetriesAndDeletionReconcileBothTeamsAfterReload() {
        Competition competition = scope();
        Long home = competition.getTeams().get(0).getId(), away = competition.getTeams().get(1).getId(), league = competition.getId();
        Match match = domain.create(fixture(competition, 2026, "SCHEDULED", null, null), author());
        Long id = match.getId();
        assertThat(statistics.find(home, league, 2026).getTotalMatches()).isZero();
        domain.updateStatus(id, "PLAYING", author());
        domain.updateScore(id, MatchScore.totals(3, 1), null, author());
        assertThat(statistics.find(home, league, 2026).getTotalMatches()).isZero();
        domain.updateStatus(id, "FINISHED", author());
        em.flush(); em.clear();
        assertThat(statistics.find(home, league, 2026).getWins()).isEqualTo(1);
        assertThat(statistics.find(away, league, 2026).getGoalsFor()).isEqualTo(1);
        domain.updateStatus(id, "FINISHED", author());
        statistics.backfill(league, 2026, id - 1, 1);
        domain.updateScore(id, MatchScore.totals(0, 0), null, author());
        em.flush(); em.clear();
        TeamStatistics corrected = statistics.find(home, league, 2026);
        assertThat(corrected.getTotalMatches()).isEqualTo(1);
        assertThat(corrected.getWins()).isZero(); assertThat(corrected.getDraws()).isEqualTo(1);
        assertThat(corrected.getGoalsFor()).isZero(); assertThat(corrected.getTotalMatches()).isPositive();
        assertThat(statistics.find(away, league, 2026).getGoalsAgainst()).isZero();
        domain.delete(id);
        em.flush(); em.clear();
        assertThat(statistics.find(home, league, 2026).getTotalMatches()).isZero();
        assertThat(statistics.find(away, league, 2026).getTotalMatches()).isZero();
    }

    @Test
    void separatesCompetitionAndSeasonAndMovesACorrectedManualSeasonWithoutReadingHistoryOnGet() {
        Competition first = scope();
        Competition second = competitions.save(new Competition("Other " + UUID.randomUUID(), "Spain", first.getSport(), null));
        second.getTeams().addAll(first.getTeams());
        Long team = first.getTeams().get(0).getId();
        Match one = domain.create(fixture(first, 2026, "FINISHED", 2, 1), author());
        domain.create(fixture(first, 2025, "FINISHED", 0, 1), author());
        domain.create(fixture(second, 2026, "FINISHED", 4, 0), author());
        assertThat(statistics.find(team, first.getId(), 2026).getGoalsFor()).isEqualTo(2);
        assertThat(statistics.find(team, first.getId(), 2025).getLosses()).isEqualTo(1);
        assertThat(statistics.find(team, second.getId(), 2026).getGoalsFor()).isEqualTo(4);
        Match change = fixture(first, 2027, "FINISHED", 2, 1);
        domain.update(one.getId(), change, author());
        em.flush(); em.clear();
        assertThat(statistics.find(team, first.getId(), 2026).getTotalMatches()).isZero();
        assertThat(statistics.find(team, first.getId(), 2027).getGoalsFor()).isEqualTo(2);
        assertThat(statistics.scopes(team)).hasSize(4);
    }

    @Test
    void scopedBackfillExcludesUnknownSeasonsAndCanBeRepeatedAfterExplicitAssignment() {
        Competition competition = scope();
        Match legacy = matches.saveAndFlush(fixture(competition, null, "FINISHED", 2, 1));
        Long id = legacy.getId(), team = competition.getTeams().get(0).getId(), league = competition.getId();
        assertThat(statistics.backfill(league, 2026, id - 1, 1).processed()).isZero();
        assertThat(matches.findById(id).orElseThrow().getSeason()).isNull();
        assertThat(statistics.find(team, league, 2026).getTotalMatches()).isZero();
        domain.update(id, fixture(competition, 2026, "FINISHED", 2, 1), author());
        statistics.backfill(league, 2026, id - 1, 1); statistics.backfill(league, 2026, id - 1, 1);
        em.flush(); em.clear();
        assertThat(statistics.find(team, league, 2026).getTotalMatches()).isEqualTo(1);
        assertThat(matches.findById(id).orElseThrow().getStatisticsContribution()).isNotNull();
    }

    @Test
    void backfillsOnlyTheChosenCompetitionAndSeasonFromLegacyResultsInBoundedBatches() {
        Competition selected = scope(), other = scope();
        Match first = matches.saveAndFlush(fixture(selected, 2026, "FINISHED", 3, 1));
        Match differentYear = matches.saveAndFlush(fixture(selected, 2025, "FINISHED", 9, 0));
        Match missingYear = matches.saveAndFlush(fixture(selected, null, "FINISHED", 8, 0));
        Match differentCompetition = matches.saveAndFlush(fixture(other, 2026, "FINISHED", 7, 0));
        Match upcoming = matches.saveAndFlush(fixture(selected, 2026, "SCHEDULED", null, null));
        Match last = matches.saveAndFlush(fixture(selected, 2026, "FINISHED", 0, 0));
        Long home = selected.getTeams().getFirst().getId();
        assertThat(statistics.seasons(selected.getId())).containsExactly(2026, 2025);
        StatisticsBackfillResult batch = statistics.backfill(selected.getId(), 2026, 0, 2);
        assertThat(batch.processed()).isEqualTo(2); assertThat(batch.nextAfterId()).isEqualTo(upcoming.getId()); assertThat(batch.hasMore()).isTrue();
        StatisticsBackfillResult end = statistics.backfill(selected.getId(), 2026, batch.nextAfterId(), 2);
        assertThat(end.processed()).isEqualTo(1); assertThat(end.nextAfterId()).isEqualTo(last.getId()); assertThat(end.hasMore()).isFalse();
        statistics.backfill(selected.getId(), 2026, 0, 100);
        em.flush(); em.clear();
        assertThat(statistics.find(home, selected.getId(), 2026).getTotalMatches()).isEqualTo(2);
        assertThat(statistics.find(home, selected.getId(), 2026).getGoalsFor()).isEqualTo(3);
        assertThat(matches.findById(first.getId()).orElseThrow().getStatisticsContribution()).isNotNull();
        for (Long excluded : List.of(differentYear.getId(), missingYear.getId(), differentCompetition.getId())) {
            assertThat(matches.findById(excluded).orElseThrow().getStatisticsContribution()).isNull();
        }
        assertThat(summaries.findByTeamIdAndCompetitionIdAndSeason(home, selected.getId(), 2025)).isEmpty();
    }

    @Test
    void recoversVerifiedSeasonForAProtectedImportedFinalResultAndCountsTheSavedCorrectionOnce() {
        Competition competition = scope();
        Match legacy = matches.saveAndFlush(fixture(competition, null, "FINISHED", 3, 2));
        legacy.setLastModifiedBy("manual-admin");
        domain.recoverImportedSeason(legacy.getId(), 2026);
        domain.recoverImportedSeason(legacy.getId(), 2026);
        em.flush(); em.clear();
        Match saved = matches.findById(legacy.getId()).orElseThrow();
        assertThat(saved.getLastModifiedBy()).isEqualTo("manual-admin");
        assertThat(statistics.find(saved.getHomeTeamRef().getId(), competition.getId(), 2026).getGoalsFor()).isEqualTo(3);
        assertThatThrownBy(() -> domain.recoverImportedSeason(saved.getId(), 2025)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void scopeIsUniqueAndInvalidSeasonAndUnrelatedTeamAreRejected() {
        Competition competition = scope();
        Team team = competition.getTeams().getFirst();
        assertThatThrownBy(() -> statistics.find(team.getId(), competition.getId(), 999)).isInstanceOf(IllegalArgumentException.class);
        Team unrelated = teams.saveAndFlush(new Team("Unrelated " + UUID.randomUUID(), "Spain", null));
        assertThatThrownBy(() -> statistics.find(unrelated.getId(), competition.getId(), 2026)).isInstanceOf(IllegalArgumentException.class);
        summaries.saveAndFlush(new TeamStatistics(team, competition, 2026));
        assertThatThrownBy(() -> summaries.saveAndFlush(new TeamStatistics(team, competition, 2026)))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentFinalResultsDoNotLoseUpdatesAndFailedTransactionsRollBackResultAndSummary() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transactions);
        Long league = tx.execute(status -> scope().getId());
        List<Long> participants = tx.execute(status -> competitions.findById(league).orElseThrow().getTeams().stream().map(Team::getId).toList());
        try {
            CountDownLatch start = new CountDownLatch(1);
            java.util.function.Supplier<Long> finish = () -> {
                try { start.await(); } catch (InterruptedException interrupted) { throw new RuntimeException(interrupted); }
                return tx.execute(status -> domain.create(fixture(competitions.findById(league).orElseThrow(), 2026, "FINISHED", 2, 1), author()).getId());
            };
            CompletableFuture<Long> first = CompletableFuture.supplyAsync(finish);
            CompletableFuture<Long> second = CompletableFuture.supplyAsync(finish);
            start.countDown();
            Long firstId = first.get(40, java.util.concurrent.TimeUnit.SECONDS);
            second.get(40, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(statistics.find(participants.getFirst(), league, 2026).getWins()).isEqualTo(2);
            assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
                domain.updateScore(firstId, MatchScore.totals(0, 0), null, author());
                throw new IllegalStateException("simulate failure after summary update");
            })).isInstanceOf(IllegalStateException.class);
            assertThat(statistics.find(participants.getFirst(), league, 2026).getWins()).isEqualTo(2);
            assertThat(matches.findById(firstId).orElseThrow().getScore()).isEqualTo(MatchScore.totals(2, 1));
        } finally {
            tx.executeWithoutResult(status -> {
                for (Match match : matches.findByCompetitionId(league)) domain.delete(match.getId());
                summaries.deleteByCompetitionId(league); summaries.flush();
                competitions.deleteById(league); competitions.flush();
                participants.forEach(teams::deleteById);
            });
        }
    }
}
