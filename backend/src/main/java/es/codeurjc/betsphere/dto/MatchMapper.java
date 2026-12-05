package es.codeurjc.betsphere.dto;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.MatchScore;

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
    @Mapping(target = "competition", source = "competition")
    @Mapping(target = "bestOfSets", source = "effectiveBestOfSets")
    @Mapping(target = "scoreRule", source = "competition.sport.scoreRule")
    MatchDetailDTO toDetailDTO(Match match);

    CompetitionSummaryDTO toSummaryDTO(es.codeurjc.betsphere.model.Competition competition);

    @Mapping(target = "homeTeamRef.id", source = "homeTeamId")
    @Mapping(target = "awayTeamRef.id", source = "awayTeamId")
    @Mapping(target = "competition.id", source = "competitionId")
    @Mapping(target = "finishedAt", ignore = true)
    Match toEntity(MatchDTO dto);

    MatchScore toScore(MatchScoreDTO dto);

    List<MatchDTO> toDTOs(List<Match> matches);
}
