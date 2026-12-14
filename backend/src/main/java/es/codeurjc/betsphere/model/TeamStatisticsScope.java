package es.codeurjc.betsphere.model;

public record TeamStatisticsScope(Long teamId, Long competitionId, int season) implements Comparable<TeamStatisticsScope> {
    @Override public int compareTo(TeamStatisticsScope other) {
        int team = teamId.compareTo(other.teamId);
        if (team != 0) return team;
        int competition = competitionId.compareTo(other.competitionId);
        return competition != 0 ? competition : Integer.compare(season, other.season);
    }
}
