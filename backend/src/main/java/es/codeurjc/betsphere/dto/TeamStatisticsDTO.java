package es.codeurjc.betsphere.dto;


public record TeamStatisticsDTO(Long teamId, Long competitionId, int season, boolean supported, boolean hasResults,
        Long totalMatches, Long wins, Long draws, Long losses, Long goalsFor, Long goalsAgainst,
        Long goalDifference, Double goalsForPerMatch, Double goalsAgainstPerMatch) { }
