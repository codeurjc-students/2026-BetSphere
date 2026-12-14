package es.codeurjc.betsphere.dto;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.model.TeamStatistics;
import es.codeurjc.betsphere.model.StatisticsBackfillResult;

@Mapper(componentModel = "spring")
public interface TeamStatisticsMapper {
    default TeamStatisticsDTO toDTO(TeamStatistics statistics) {
        Long teamId = statistics.getTeam().getId();
        Long competitionId = statistics.getCompetition().getId();
        if (statistics.getCompetition().getSport().getScoreRule() != ScoreRule.FOOTBALL) {
            return new TeamStatisticsDTO(teamId, competitionId, statistics.getSeason(), false, false,
                    null, null, null, null, null, null, null, null, null);
        }
        long played = statistics.getTotalMatches();
        return new TeamStatisticsDTO(teamId, competitionId, statistics.getSeason(), true, played > 0,
                played, statistics.getWins(), statistics.getDraws(), statistics.getLosses(),
                statistics.getGoalsFor(), statistics.getGoalsAgainst(), statistics.getGoalDifference(),
                played == 0 ? null : (double) statistics.getGoalsFor() / played,
                played == 0 ? null : (double) statistics.getGoalsAgainst() / played);
    }

    @Mapping(target = "competitionId", source = "competition.id")
    @Mapping(target = "competitionName", source = "competition.name")
    TeamStatisticsScopeDTO toScopeDTO(TeamStatistics statistics);

    StatisticsBackfillDTO toDTO(StatisticsBackfillResult result);
}
