package es.codeurjc.betsphere.dto;

import es.codeurjc.betsphere.model.TeamStatistics;

public record TeamStatisticsDTO(Long teamId, Long competitionId, int season, boolean supported, boolean hasResults,
        Long totalMatches, Long wins, Long draws, Long losses, Long goalsFor, Long goalsAgainst,
        Long goalDifference, Double goalsForPerMatch, Double goalsAgainstPerMatch) {
    public static TeamStatisticsDTO from(TeamStatistics statistics) {
        long played = statistics.getTotalMatches();
        return new TeamStatisticsDTO(statistics.getTeam().getId(), statistics.getCompetition().getId(), statistics.getSeason(),
                true, played > 0, played, statistics.getWins(), statistics.getDraws(), statistics.getLosses(),
                statistics.getGoalsFor(), statistics.getGoalsAgainst(), statistics.getGoalDifference(),
                played == 0 ? null : (double) statistics.getGoalsFor() / played,
                played == 0 ? null : (double) statistics.getGoalsAgainst() / played);
    }
    public static TeamStatisticsDTO unsupported(Long teamId, Long competitionId, int season) {
        return new TeamStatisticsDTO(teamId, competitionId, season, false, false,
                null, null, null, null, null, null, null, null, null);
    }
}
