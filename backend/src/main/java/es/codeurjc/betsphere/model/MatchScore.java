package es.codeurjc.betsphere.model;

import java.util.List;

public record MatchScore(Integer homeTotal, Integer awayTotal, List<SetScore> sets) {

    public MatchScore {
        if (sets != null && sets.stream().anyMatch(java.util.Objects::isNull)) {
            throw new IllegalArgumentException("A set cannot be null.");
        }
        sets = sets == null ? List.of() : List.copyOf(sets);
        if (sets.isEmpty()) {
            if (homeTotal == null || awayTotal == null || homeTotal < 0 || awayTotal < 0) {
                throw new IllegalArgumentException("A totals score requires two non-negative totals.");
            }
        } else {
            if (homeTotal != null || awayTotal != null) {
                throw new IllegalArgumentException("A sets score cannot also have totals.");
            }
            for (int index = 0; index < sets.size() - 1; index++) {
                if (!sets.get(index).completed()) {
                    throw new IllegalArgumentException("Only the last set can be in progress.");
                }
            }
        }
    }

    public static MatchScore totals(int homeTotal, int awayTotal) {
        return new MatchScore(homeTotal, awayTotal, List.of());
    }

    public static MatchScore bySets(List<SetScore> sets) {
        return new MatchScore(null, null, sets);
    }

    public int homeSetsWon() {
        return (int) sets.stream()
                .filter(SetScore::completed)
                .filter(set -> set.homeGames() > set.awayGames())
                .count();
    }

    public int awaySetsWon() {
        return (int) sets.stream()
                .filter(SetScore::completed)
                .filter(set -> set.awayGames() > set.homeGames())
                .count();
    }

    public record SetScore(int homeGames, int awayGames, boolean completed) {

        public SetScore {
            if (homeGames < 0 || awayGames < 0) {
                throw new IllegalArgumentException("Set games must be non-negative.");
            }
            if (completed && homeGames == awayGames) {
                throw new IllegalArgumentException("A completed set requires a winner.");
            }
        }
    }
}
