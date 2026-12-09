export interface MatchSyncDTO {
    matchId: number;
    provider: "FOOTBALL_DATA";
    paused: boolean;
    lastSuccessfulSyncAt: string | null;
    stale: boolean;
}

export type MatchSyncOutcome = "UPDATED" | "UNCHANGED" | "PAUSED" | "MISSING_FROM_FEED" | "CONFLICT" | "WRITE_FAILED" | "UNSUPPORTED_STATUS" | "INCOMPLETE_SCORE";
