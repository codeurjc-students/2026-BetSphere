package es.codeurjc.betsphere.integration.database;

import static es.codeurjc.betsphere.model.SportsDataProvider.FOOTBALL_DATA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.ExternalMatchReference;
import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.repository.CompetitionRepository;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;
import es.codeurjc.betsphere.repository.MatchRepository;
import es.codeurjc.betsphere.repository.SportRepository;
import es.codeurjc.betsphere.repository.TeamRepository;
import es.codeurjc.betsphere.support.MysqlTestConfiguration;
import jakarta.persistence.EntityManager;

@SpringBootTest
@Import(MysqlTestConfiguration.class)
@Transactional
class ExternalMatchReferenceIntegrationTest {

    @Autowired private ExternalMatchReferenceRepository references;
    @Autowired private MatchRepository matches;
    @Autowired private CompetitionRepository competitions;
    @Autowired private SportRepository sports;
    @Autowired private TeamRepository teams;
    @Autowired private EntityManager entityManager;

    @Test
    void changingKickoffKeepsTheReferenceLocalMatchAndParticipants() {
        var match = newMatch();
        var reference = references.saveAndFlush(new ExternalMatchReference(FOOTBALL_DATA, 564770L, match));
        var referenceId = reference.getId();
        var matchId = match.getId();
        var homeId = match.getHomeTeamRef().getId();
        var awayId = match.getAwayTeamRef().getId();
        var competitionId = match.getCompetition().getId();
        var matchCount = matches.count();
        var referenceCount = references.count();
        entityManager.clear();

        var loaded = references.findByProviderAndExternalId(FOOTBALL_DATA, 564770L).orElseThrow();
        var changedKickoff = LocalDateTime.of(2026, 12, 20, 20, 0);
        loaded.getMatch().setMatchDate(changedKickoff);
        matches.saveAndFlush(loaded.getMatch());
        entityManager.clear();

        var updated = references.findByProviderAndExternalId(FOOTBALL_DATA, 564770L).orElseThrow();
        assertThat(updated.getId()).isEqualTo(referenceId);
        assertThat(updated.getMatch().getId()).isEqualTo(matchId);
        assertThat(updated.getMatch().getMatchDate()).isEqualTo(changedKickoff);
        assertThat(updated.getMatch().getHomeTeamRef().getId()).isEqualTo(homeId);
        assertThat(updated.getMatch().getAwayTeamRef().getId()).isEqualTo(awayId);
        assertThat(updated.getMatch().getCompetition().getId()).isEqualTo(competitionId);
        assertThat(updated.getMatch().getHomeOdds()).isEqualTo(2.1);
        assertThat(updated.getMatch().getGameStatus()).isEqualTo("SCHEDULED");
        assertThat(matches.count()).isEqualTo(matchCount);
        assertThat(references.count()).isEqualTo(referenceCount);
        assertThat(references.findByMatchId(matchId))
                .get().extracting(ExternalMatchReference::getExternalId).isEqualTo(564770L);
    }

    @Test
    void sameProviderIdentityCannotPointToTwoLocalMatches() {
        var first = newMatch();
        var second = matches.save(new Match("Other home", "Other away",
                LocalDateTime.of(2026, 12, 18, 19, 0), 2.0, 3.0, 4.0, "SCHEDULED"));
        references.saveAndFlush(new ExternalMatchReference(FOOTBALL_DATA, 564770L, first));

        assertThatThrownBy(() -> references.saveAndFlush(
                new ExternalMatchReference(FOOTBALL_DATA, 564770L, second)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void localMatchCannotHaveTwoExternalReferences() {
        var match = newMatch();
        references.saveAndFlush(new ExternalMatchReference(FOOTBALL_DATA, 564770L, match));

        assertThatThrownBy(() -> references.saveAndFlush(
                new ExternalMatchReference(FOOTBALL_DATA, 564771L, match)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletingTheReferenceKeepsTheLocalMatch() {
        var match = newMatch();
        var matchId = match.getId();
        var reference = references.saveAndFlush(new ExternalMatchReference(FOOTBALL_DATA, 564770L, match));

        references.delete(reference);
        references.flush();
        entityManager.clear();

        assertThat(references.findByProviderAndExternalId(FOOTBALL_DATA, 564770L)).isEmpty();
        assertThat(matches.findById(matchId)).isPresent();
    }

    private Match newMatch() {
        var football = sports.findByName("Football").orElseThrow();
        var home = teams.save(new Team("Referenced match home QA", "Spain", null));
        var away = teams.save(new Team("Referenced match away QA", "Spain", null));
        var competition = new Competition("Referenced match league QA", "Spain", football, null);
        competition.getTeams().add(home);
        competition.getTeams().add(away);
        competitions.save(competition);
        var match = new Match(home.getName(), away.getName(),
                LocalDateTime.of(2026, 12, 18, 19, 0), 2.1, 3.2, 3.5, "SCHEDULED");
        match.setCompetition(competition);
        match.setHomeTeamRef(home);
        match.setAwayTeamRef(away);
        return matches.save(match);
    }

    @Test
    void overdueRecoveryFindsADecemberSixFixtureAndStopsSelectingItAfterItFinishes() {
        Match match = newMatch();
        match.setMatchDate(LocalDateTime.of(2026, 12, 6, 21, 0));
        ExternalMatchReference reference = references.saveAndFlush(new ExternalMatchReference(FOOTBALL_DATA, 564771L, match));
        LocalDateTime cutoff = LocalDateTime.of(2026, 12, 8, 21, 0);
        org.springframework.data.domain.PageRequest page = org.springframework.data.domain.PageRequest.of(0, 20);
        assertThat(references.findEligibleMatchIds(FOOTBALL_DATA, es.codeurjc.betsphere.model.ScoreRule.FOOTBALL,
                cutoff, cutoff.plusDays(1), 0L, page)).isEmpty();
        assertThat(references.findOverdueMatchIds(FOOTBALL_DATA, es.codeurjc.betsphere.model.ScoreRule.FOOTBALL,
                cutoff, 0L, page)).containsExactly(match.getId());
        assertThat(references.findOverdueMatchIds(FOOTBALL_DATA, es.codeurjc.betsphere.model.ScoreRule.FOOTBALL,
                cutoff, match.getId(), page)).isEmpty();
        reference.setSyncPaused(true);
        entityManager.flush();
        assertThat(references.findOverdueMatchIds(FOOTBALL_DATA, es.codeurjc.betsphere.model.ScoreRule.FOOTBALL,
                cutoff, 0L, page)).isEmpty();
        reference.setSyncPaused(false);
        match.setGameStatus("FINISHED");
        entityManager.flush();
        assertThat(references.findOverdueMatchIds(FOOTBALL_DATA, es.codeurjc.betsphere.model.ScoreRule.FOOTBALL,
                cutoff, 0L, page)).isEmpty();
    }

    @Test
    void eligibleSelectionExcludesPausedFinishedAndOutOfWindowMatchesAndHonorsTheCursor() {
        Match match = newMatch();
        ExternalMatchReference reference = references.saveAndFlush(new ExternalMatchReference(FOOTBALL_DATA, 564770L, match));
        LocalDateTime from = match.getMatchDate().minusHours(1);
        LocalDateTime to = match.getMatchDate().plusHours(1);
        org.springframework.data.domain.PageRequest page = org.springframework.data.domain.PageRequest.of(0, 20);
        assertThat(references.findEligibleMatchIds(FOOTBALL_DATA, es.codeurjc.betsphere.model.ScoreRule.FOOTBALL,
                from, to, match.getId() - 1, page)).containsExactly(match.getId());
        assertThat(references.findEligibleMatchIds(FOOTBALL_DATA, es.codeurjc.betsphere.model.ScoreRule.FOOTBALL,
                from, to, match.getId(), page)).isEmpty();
        reference.setSyncPaused(true);
        entityManager.flush();
        assertThat(references.findEligibleMatchIds(FOOTBALL_DATA, es.codeurjc.betsphere.model.ScoreRule.FOOTBALL,
                from, to, match.getId() - 1, page)).isEmpty();
        reference.setSyncPaused(false);
        match.setGameStatus("FINISHED");
        entityManager.flush();
        assertThat(references.findEligibleMatchIds(FOOTBALL_DATA, es.codeurjc.betsphere.model.ScoreRule.FOOTBALL,
                from, to, match.getId() - 1, page)).isEmpty();
        match.setGameStatus("SCHEDULED");
        match.setMatchDate(to.plusDays(2));
        entityManager.flush();
        assertThat(references.findEligibleMatchIds(FOOTBALL_DATA, es.codeurjc.betsphere.model.ScoreRule.FOOTBALL,
                from, to, match.getId() - 1, page)).isEmpty();
    }
}
