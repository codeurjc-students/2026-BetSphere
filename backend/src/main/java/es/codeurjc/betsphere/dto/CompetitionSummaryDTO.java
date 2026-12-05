package es.codeurjc.betsphere.dto;

public record CompetitionSummaryDTO(Long id, String name, String country, String iconUrl, SportSummaryDTO sport,
        Integer defaultBestOfSets) {}
