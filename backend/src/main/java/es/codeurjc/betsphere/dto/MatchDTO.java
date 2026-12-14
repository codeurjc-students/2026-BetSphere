package es.codeurjc.betsphere.dto;
import java.time.LocalDateTime;
import es.codeurjc.betsphere.model.ScoreRule;

public record MatchDTO(
        Long id,
        String homeTeam,
        String awayTeam,
        LocalDateTime matchDate,
        Double homeOdds,
        Double drawOdds,
        Double awayOdds,
        String gameStatus,
        Long homeTeamId,
        Long awayTeamId,
        Long competitionId,
        String homeTeamLogoUrl,
        String awayTeamLogoUrl,
        MatchScoreDTO score,
        Integer bestOfSets,
        LocalDateTime finishedAt,
        ScoreRule scoreRule,
        Integer season
) {
}
