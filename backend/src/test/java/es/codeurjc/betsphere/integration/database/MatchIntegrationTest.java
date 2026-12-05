package es.codeurjc.betsphere.integration.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;

import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.MatchScore;
import es.codeurjc.betsphere.model.MatchScore.SetScore;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.repository.CompetitionRepository;
import es.codeurjc.betsphere.repository.MatchRepository;
import es.codeurjc.betsphere.service.MatchService;

@SpringBootTest
@Testcontainers
class MatchIntegrationTest {

    @Container
    @ServiceConnection
    static MySQLContainer<?> mysqlContainer = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("betsphere_test")
            .withUsername("test")
            .withPassword("test");

    @Autowired
    private MatchRepository matchRepository;

    @Autowired
    private MatchService matchService;

    @Autowired
    private CompetitionRepository competitionRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldSaveAndRetrieveMatchFromRealDatabase() {
        matchRepository.deleteAll();

        Match newMatch = new Match("Liverpool", "Chelsea", LocalDateTime.now(), 2.00, 3.10, 3.50, "SCHEDULED");
        matchRepository.save(newMatch);

        List<Match> matches = matchService.getAllMatches();

        assertEquals(1, matches.size());
        assertEquals("Liverpool", matches.get(0).getHomeTeam());
        assertEquals("Chelsea", matches.get(0).getAwayTeam());
        assertTrue(mysqlContainer.isRunning());
    }

    @Test
    void persistsTotalsAndOrderedSetsWhileKeepingUnscoredMatches() {
        LocalDateTime now = LocalDateTime.now();
        Match football = new Match("Arsenal", "Everton", now, 2.0, 3.0, 4.0, "FINISHED");
        football.setScore(MatchScore.totals(0, 0));
        Match basketball = new Match("ALBA Berlin", "Olympiacos", now, 2.0, null, 4.0, "FINISHED");
        basketball.setScore(MatchScore.totals(82, 76));
        Match tennis = new Match("Player one", "Player two", now, 2.0, null, 4.0, "PLAYING");
        tennis.setScore(MatchScore.bySets(List.of(
                new SetScore(6, 4, true), new SetScore(3, 6, true), new SetScore(5, 2, false))));
        Match scheduled = new Match("Chelsea", "Liverpool", now, 2.0, 3.0, 4.0, "SCHEDULED");
        matchRepository.saveAllAndFlush(List.of(football, basketball, tennis, scheduled));

        assertEquals(football.getScore(), matchRepository.findById(football.getId()).orElseThrow().getScore());
        assertEquals(basketball.getScore(), matchRepository.findById(basketball.getId()).orElseThrow().getScore());
        assertEquals(tennis.getScore(), matchRepository.findById(tennis.getId()).orElseThrow().getScore());
        assertNull(matchRepository.findById(scheduled.getId()).orElseThrow().getScore());
    }

    @Test
    @Transactional
    void persistsCompetitionFormatAndMatchOverride() {
        var competition = competitionRepository.findAll().stream()
                .filter(item -> item.getSport().getScoreRule() == ScoreRule.TENNIS)
                .findFirst().orElseThrow();
        assertEquals(3, competition.getDefaultBestOfSets());
        var match = new Match("Player one", "Player two", LocalDateTime.now(), 2.0, null, 4.0, "SCHEDULED");
        match.setCompetition(competition);
        match.setBestOfSets(5);
        matchRepository.saveAndFlush(match);
        entityManager.clear();

        var reloaded = matchRepository.findById(match.getId()).orElseThrow();
        assertEquals(5, reloaded.getBestOfSets());
        assertEquals(5, reloaded.getEffectiveBestOfSets());
    }

    @Test
    void readsSecondPageFromMysql() {
        matchRepository.deleteAll();
        matchRepository.save(new Match("Liverpool", "Chelsea", LocalDateTime.now(), 2.0, 3.0, 4.0, "SCHEDULED"));
        Match second = matchRepository.save(
                new Match("Arsenal", "Everton", LocalDateTime.now(), 2.0, 3.0, 4.0, "SCHEDULED"));
        var request = PageRequest.of(
                1, 1, Sort.by("id"));

        var page = matchService.getAllMatches(request);

        assertEquals(List.of(second.getId()), page.map(Match::getId).getContent());
        assertEquals(2, page.getTotalElements());
        assertTrue(page.isLast());
    }

    @Test
    void searchesEitherTeamIgnoringCaseAndPaginatesOnlyMatchingStatuses() {
        matchRepository.deleteAll();
        var now = LocalDateTime.now();
        matchRepository.save(new Match("Chelsea", "Liverpool", now, 2.0, 3.0, 4.0, "FINISHED"));
        var second = matchRepository.save(new Match("Arsenal", "Chelsea", now, 2.0, 3.0, 4.0, "FINISHED"));
        matchRepository.save(new Match("Chelsea", "Everton", now.plusDays(1), 2.0, 3.0, 4.0, "SCHEDULED"));
        matchRepository.save(new Match("Arsenal", "Everton", now, 2.0, 3.0, 4.0, "FINISHED"));

        var page = matchService.searchMatches(" cHeLsEa ", "FINISHED", PageRequest.of(1, 1, Sort.by("id")));

        assertEquals(List.of(second.getId()), page.map(Match::getId).getContent());
        assertEquals(2, page.getTotalElements());
        assertEquals(1, page.getNumber());
        assertTrue(page.isLast());
        assertEquals(3, matchService.searchMatches("Chelsea", null, PageRequest.of(0, 10)).getTotalElements());
        assertEquals(3, matchService.searchMatches(null, "FINISHED", PageRequest.of(0, 10)).getTotalElements());
        assertTrue(matchService.searchMatches("NoSuchTeam", "FINISHED", PageRequest.of(0, 10)).isEmpty());
    }

    @Test
    void liveSearchIncludesBothLegacyAndCurrentStatusNames() {
        matchRepository.deleteAll();
        var old = matchRepository.save(new Match("Live Home", "Live Away", LocalDateTime.now(), 2.0, null, 2.0, "LIVE"));
        var current = matchRepository.save(new Match("Live Home", "Other", LocalDateTime.now(), 2.0, null, 2.0, "PLAYING"));
        matchRepository.save(new Match("Live Home", "Scheduled", LocalDateTime.now(), 2.0, null, 2.0, "SCHEDULED"));
        for (String status : List.of("LIVE", "PLAYING")) {
            var matches = matchService.searchMatches("Live Home", status, PageRequest.of(0, 10, Sort.by("id")));
            assertEquals(List.of(old.getId(), current.getId()), matches.map(Match::getId).getContent());
        }
    }

    @Test
    void scheduledSearchIncludesOverdueMatchesAndExcludesFinishedMatches() {
        matchRepository.deleteAll();
        var now = LocalDateTime.now();
        var overdue = matchRepository.save(new Match("Chelsea", "Liverpool", now.minusDays(1), 2.0, 3.0, 4.0, "SCHEDULED"));
        var upcoming = matchRepository.save(new Match("Arsenal", "Chelsea", now.plusDays(1), 2.0, 3.0, 4.0, "SCHEDULED"));
        matchRepository.save(new Match("Chelsea", "Everton", now.plusDays(2), 2.0, 3.0, 4.0, "FINISHED"));

        var page = matchService.searchMatches("Chelsea", "SCHEDULED", PageRequest.of(0, 10, Sort.by("id")));

        assertEquals(List.of(overdue.getId(), upcoming.getId()), page.map(Match::getId).getContent());
        assertEquals(2, page.getTotalElements());
    }
}
