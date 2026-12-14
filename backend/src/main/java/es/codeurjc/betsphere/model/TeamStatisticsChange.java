package es.codeurjc.betsphere.model;

/** Signed contribution of a saved result; zero changes also register available scopes. */
public record TeamStatisticsChange(long totalMatches, long wins, long draws, long losses, long goalsFor, long goalsAgainst) {
    public static final TeamStatisticsChange ZERO = new TeamStatisticsChange(0, 0, 0, 0, 0, 0);
    public static TeamStatisticsChange result(int scored, int conceded, int sign) {
        if (scored < 0 || conceded < 0 || (sign != 1 && sign != -1)) throw new IllegalArgumentException("Invalid result contribution.");
        return new TeamStatisticsChange(sign, scored > conceded ? sign : 0, scored == conceded ? sign : 0,
                scored < conceded ? sign : 0, (long) scored * sign, (long) conceded * sign);
    }
    public TeamStatisticsChange plus(TeamStatisticsChange other) {
        return new TeamStatisticsChange(Math.addExact(totalMatches, other.totalMatches), Math.addExact(wins, other.wins),
                Math.addExact(draws, other.draws), Math.addExact(losses, other.losses),
                Math.addExact(goalsFor, other.goalsFor), Math.addExact(goalsAgainst, other.goalsAgainst));
    }
}
