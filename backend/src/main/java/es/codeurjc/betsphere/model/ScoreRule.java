package es.codeurjc.betsphere.model;

public enum ScoreRule {
    FOOTBALL,
    BASKETBALL,
    TENNIS;

    public void validate(MatchScore score, boolean finished, Integer bestOfSets) {
        if (this == TENNIS) {
            validateTennis(score, finished, bestOfSets);
            return;
        }
        if (!score.sets().isEmpty()) {
            throw new IllegalArgumentException("This sport requires a totals score.");
        }
        if (this == BASKETBALL && finished && score.homeTotal().equals(score.awayTotal())) {
            throw new IllegalArgumentException("A finished basketball match requires a winner.");
        }
    }

    public static void validateBestOfSets(Integer bestOfSets) {
        if (bestOfSets != null && bestOfSets != 3 && bestOfSets != 5) {
            throw new IllegalArgumentException("A tennis match must be best of three or five sets.");
        }
    }

    private static void validateTennis(MatchScore score, boolean finished, Integer bestOfSets) {
        validateBestOfSets(bestOfSets);
        if (bestOfSets == null || score.sets().isEmpty()) {
            throw new IllegalArgumentException("Tennis requires sets and a configured match format.");
        }
        int setsToWin = bestOfSets / 2 + 1;
        int homeWins = 0;
        int awayWins = 0;
        for (MatchScore.SetScore set : score.sets()) {
            if (homeWins == setsToWin || awayWins == setsToWin) {
                throw new IllegalArgumentException("A match cannot continue after a player has won.");
            }
            int higher = Math.max(set.homeGames(), set.awayGames());
            int lower = Math.min(set.homeGames(), set.awayGames());
            boolean winningSet = (higher == 6 && lower <= 4) || (higher == 7 && (lower == 5 || lower == 6));
            boolean playableSet = higher <= 5 || (higher == 6 && lower >= 5 && lower <= 6);
            if (set.completed() != winningSet || (!set.completed() && !playableSet)) {
                throw new IllegalArgumentException("Invalid score for a tennis set with a tie-break at 6-6.");
            }
            if (set.completed()) {
                if (set.homeGames() > set.awayGames()) {
                    homeWins++;
                } else {
                    awayWins++;
                }
            }
        }
        if (finished && homeWins != setsToWin && awayWins != setsToWin) {
            throw new IllegalArgumentException("The winner has not won the required number of sets.");
        }
    }
}
