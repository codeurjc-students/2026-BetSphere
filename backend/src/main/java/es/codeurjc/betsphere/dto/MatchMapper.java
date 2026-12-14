package es.codeurjc.betsphere.dto;

import java.util.List;

import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.MatchScore;
import es.codeurjc.betsphere.dto.importing.MatchSyncControlDTO;
import es.codeurjc.betsphere.model.importing.MatchSyncControl;

@Mapper(componentModel = "spring")
public interface MatchMapper {

    @Mapping(target = "homeTeamId", source = "homeTeamRef.id")
    @Mapping(target = "awayTeamId", source = "awayTeamRef.id")
    @Mapping(target = "competitionId", source = "competition.id")
    @Mapping(target = "homeTeamLogoUrl", source = "homeTeamRef.logoUrl")
    @Mapping(target = "awayTeamLogoUrl", source = "awayTeamRef.logoUrl")
    @Mapping(target = "bestOfSets", source = "effectiveBestOfSets")
    @Mapping(target = "scoreRule", source = "competition.sport.scoreRule")
    MatchDTO toDTO(Match match);

    @Mapping(target = "homeTeam", source = "homeTeamRef")
    @Mapping(target = "awayTeam", source = "awayTeamRef")
    @Mapping(target = "homeTeamName", source = "homeTeam")
    @Mapping(target = "awayTeamName", source = "awayTeam")
    @Mapping(target = "competition", source = "competition")
    @Mapping(target = "bestOfSets", source = "effectiveBestOfSets")
    @Mapping(target = "scoreRule", source = "competition.sport.scoreRule")
    @Mapping(target = "lastModifiedBy", expression = "java(administrator ? match.getLastModifiedBy() : null)")
    @Mapping(target = "lastModifiedAt", expression = "java(administrator ? match.getLastModifiedAt() : null)")
    @Mapping(target = "synchronization", expression = "java(synchronization)")
    MatchDetailDTO toDetailDTO(Match match, @Context boolean administrator, @Context MatchSyncControlDTO synchronization);

    MatchSyncControlDTO toSynchronizationDTO(MatchSyncControl control);

    CompetitionSummaryDTO toSummaryDTO(es.codeurjc.betsphere.model.Competition competition);

    @Mapping(target = "homeTeamRef.id", source = "homeTeamId")
    @Mapping(target = "awayTeamRef.id", source = "awayTeamId")
    @Mapping(target = "competition.id", source = "competitionId")
    @Mapping(target = "lastModifiedById", ignore = true)
    @Mapping(target = "lastModifiedBy", ignore = true)
    @Mapping(target = "lastModifiedAt", ignore = true)
    @Mapping(target = "finishedAt", ignore = true)
    @Mapping(target = "statisticsContribution", ignore = true)
    Match toEntity(MatchDTO dto);

    MatchScore toScore(MatchScoreDTO dto);

    List<MatchDTO> toDTOs(List<Match> matches);
}
