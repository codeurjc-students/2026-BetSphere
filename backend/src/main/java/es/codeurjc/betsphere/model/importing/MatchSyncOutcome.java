package es.codeurjc.betsphere.model.importing;

public enum MatchSyncOutcome {
    UPDATED, UNCHANGED, MISSING_FROM_FEED, INCOMPLETE_SCORE, UNSUPPORTED_STATUS, CONFLICT, WRITE_FAILED, PAUSED
}
