package es.codeurjc.betsphere.model;

public record StatisticsBackfillResult(int processed, long nextAfterId, boolean hasMore) { }
