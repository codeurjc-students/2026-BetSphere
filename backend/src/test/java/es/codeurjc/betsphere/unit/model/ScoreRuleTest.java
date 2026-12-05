package es.codeurjc.betsphere.unit.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.MatchScore;
import es.codeurjc.betsphere.model.MatchScore.SetScore;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.model.Sport;

class ScoreRuleTest {

    @Test
    void footballAcceptsAFinalDrawWhileBasketballRequiresAWinner() {
        var draw = MatchScore.totals(82, 82);
        assertDoesNotThrow(() -> ScoreRule.FOOTBALL.validate(draw, true, null));
        assertDoesNotThrow(() -> ScoreRule.BASKETBALL.validate(draw, false, null));
        assertThrows(IllegalArgumentException.class, () -> ScoreRule.BASKETBALL.validate(draw, true, null));
        assertDoesNotThrow(() -> ScoreRule.BASKETBALL.validate(MatchScore.totals(82, 76), true, null));
    }

    @Test
    void twoWinningSetsFinishBestOfThreeButNotBestOfFive() {
        var twoSets = MatchScore.bySets(List.of(new SetScore(6, 4, true), new SetScore(7, 6, true)));
        assertDoesNotThrow(() -> ScoreRule.TENNIS.validate(twoSets, true, 3));
        assertThrows(IllegalArgumentException.class, () -> ScoreRule.TENNIS.validate(twoSets, true, 5));
        assertDoesNotThrow(() -> ScoreRule.TENNIS.validate(twoSets, false, 5));

        var threeSets = MatchScore.bySets(List.of(
                new SetScore(6, 4, true), new SetScore(7, 6, true), new SetScore(7, 5, true)));
        assertDoesNotThrow(() -> ScoreRule.TENNIS.validate(threeSets, true, 5));
        assertThrows(IllegalArgumentException.class, () -> ScoreRule.TENNIS.validate(threeSets, true, 3));
    }

    @Test
    void tennisRejectsInvalidSetsAndMismatchedFormats() {
        var incomplete = MatchScore.bySets(List.of(new SetScore(5, 2, false)));
        assertDoesNotThrow(() -> ScoreRule.TENNIS.validate(incomplete, false, 3));
        assertThrows(IllegalArgumentException.class, () -> ScoreRule.TENNIS.validate(incomplete, true, 3));
        var invalid = MatchScore.bySets(List.of(new SetScore(2, 1, true)));
        assertThrows(IllegalArgumentException.class, () -> ScoreRule.TENNIS.validate(invalid, false, 3));
        var invalidUnfinished = MatchScore.bySets(List.of(new SetScore(6, 4, false)));
        assertThrows(IllegalArgumentException.class, () -> ScoreRule.TENNIS.validate(invalidUnfinished, false, 3));
        assertThrows(IllegalArgumentException.class, () -> ScoreRule.FOOTBALL.validate(incomplete, false, null));
        assertThrows(IllegalArgumentException.class, () -> ScoreRule.TENNIS.validate(MatchScore.totals(2, 1), false, 3));
    }

    @Test
    void matchUsesCompetitionFormatUnlessItHasAnOverride() {
        var sport = new Sport("Tennis", null);
        sport.setScoreRule(ScoreRule.TENNIS);
        var competition = new Competition("Tournament", "Spain", sport, null);
        competition.setDefaultBestOfSets(3);
        var match = new Match();
        match.setCompetition(competition);
        match.setGameStatus("FINISHED");
        match.setScore(MatchScore.bySets(List.of(new SetScore(6, 4, true), new SetScore(6, 3, true))));

        assertEquals(3, match.getEffectiveBestOfSets());
        assertDoesNotThrow(match::validateScore);
        match.setBestOfSets(5);
        assertEquals(5, match.getEffectiveBestOfSets());
        assertThrows(IllegalArgumentException.class, match::validateScore);
        match.setBestOfSets(null);
        assertEquals(3, match.getEffectiveBestOfSets());
        assertThrows(IllegalArgumentException.class, () -> competition.setDefaultBestOfSets(4));
        assertThrows(IllegalArgumentException.class, () -> match.setBestOfSets(4));
    }
}
