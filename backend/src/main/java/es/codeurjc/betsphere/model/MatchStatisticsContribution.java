package es.codeurjc.betsphere.model;

/** Last result applied to summaries. Stored with the match so retries and backfills are idempotent. */
public record MatchStatisticsContribution(Long homeTeamId, Long awayTeamId, Long competitionId,
        int season, int homeGoals, int awayGoals) {
    public static MatchStatisticsContribution from(Match match) {
        if (!"FINISHED".equals(match.getGameStatus()) || match.getSeason() == null
                || match.getHomeTeamRef() == null || match.getAwayTeamRef() == null
                || match.getCompetition() == null || match.getCompetition().getSport() == null
                || match.getCompetition().getSport().getScoreRule() != ScoreRule.FOOTBALL
                || match.getScore() == null) return null;
        if (match.getHomeTeamRef().getId() == null || match.getAwayTeamRef().getId() == null
                || match.getHomeTeamRef().getId().equals(match.getAwayTeamRef().getId())
                || match.getCompetition().getId() == null) return null;
        try { match.validateScore(); }
        catch (IllegalArgumentException invalidLegacyScore) { return null; }
        return new MatchStatisticsContribution(match.getHomeTeamRef().getId(), match.getAwayTeamRef().getId(),
                match.getCompetition().getId(), match.getSeason(), match.getScore().homeTotal(), match.getScore().awayTotal());
    }
}
