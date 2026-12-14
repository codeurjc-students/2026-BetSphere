package es.codeurjc.betsphere.dto;

public record StatisticsBackfillDTO(int processed, long nextAfterId, boolean hasMore) { }
