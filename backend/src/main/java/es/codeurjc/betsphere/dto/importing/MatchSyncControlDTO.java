package es.codeurjc.betsphere.dto.importing;

import java.time.Instant;

public record MatchSyncControlDTO(Long matchId, boolean paused, Instant lastSuccessfulSyncAt, String provider, boolean stale) {
}
