package es.codeurjc.betsphere.model.importing;

import java.time.Instant;

public record MatchSyncControl(Long matchId, boolean paused, Instant lastSuccessfulSyncAt, String provider, boolean stale) {
}
