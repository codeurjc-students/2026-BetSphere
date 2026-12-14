package es.codeurjc.betsphere.dto;

import java.time.LocalDateTime;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.dto.importing.MatchSyncControlDTO;

/** Detailed read model for the match page. MatchDTO remains the write/list contract. */
public record MatchDetailDTO(
        Long id,
        TeamDTO homeTeam,
        TeamDTO awayTeam,
        LocalDateTime matchDate,
        Double homeOdds,
        Double drawOdds,
        Double awayOdds,
        String gameStatus,
        CompetitionSummaryDTO competition,
        MatchScoreDTO score,
        Integer bestOfSets,
        LocalDateTime finishedAt,
        ScoreRule scoreRule,
        String lastModifiedBy,
        LocalDateTime lastModifiedAt,
        String homeTeamName,
        String awayTeamName,
        MatchSyncControlDTO synchronization,
        Integer season
) {}
