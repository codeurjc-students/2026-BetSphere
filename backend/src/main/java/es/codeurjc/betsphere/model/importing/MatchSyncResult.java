package es.codeurjc.betsphere.model.importing;

/** A synchronization result without exposing managed entities. */
public record MatchSyncResult(Long matchId, MatchSyncOutcome outcome) {
}
