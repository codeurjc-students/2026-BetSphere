package es.codeurjc.betsphere.unit.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import es.codeurjc.betsphere.model.MatchScore;
import es.codeurjc.betsphere.model.MatchScore.SetScore;

class MatchScoreTest {

    @Test
    void acceptsZeroTotalsAndRejectsNegativeScores() {
        MatchScore score = MatchScore.totals(0, 0);

        assertEquals(0, score.homeTotal());
        assertEquals(0, score.awayTotal());
        assertThrows(IllegalArgumentException.class, () -> MatchScore.totals(-1, 0));
    }

    @Test
    void preservesSetOrderAndCountsOnlyCompletedSets() {
        var first = new SetScore(6, 4, true);
        var second = new SetScore(3, 6, true);
        var third = new SetScore(5, 2, false);
        var input = new ArrayList<>(List.of(first, second, third));

        MatchScore score = MatchScore.bySets(input);
        input.clear();

        assertEquals(List.of(first, second, third), score.sets());
        assertEquals(1, score.homeSetsWon());
        assertEquals(1, score.awaySetsWon());
    }

    @Test
    void rejectsMixedFormatsAndAnUnfinishedSetBeforeTheLastOne() {
        var inProgress = new SetScore(2, 1, false);
        var completed = new SetScore(6, 4, true);

        assertThrows(IllegalArgumentException.class, () -> new MatchScore(2, 1, List.of(completed)));
        assertThrows(IllegalArgumentException.class, () -> MatchScore.bySets(List.of(inProgress, completed)));
        assertThrows(IllegalArgumentException.class, () -> new SetScore(6, 6, true));
    }
}
