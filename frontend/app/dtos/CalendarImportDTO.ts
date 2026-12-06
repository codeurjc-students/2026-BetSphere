export interface CompetitionMappingDTO {
    competitionId: number;
    provider: "FOOTBALL_DATA";
    competitionCode: string;
}

export interface PendingTeamDTO {
    externalTeamId: string;
    name: string;
    candidateTeamIds: number[];
}

export type ImportIssueReason = "TEAM_REVIEW_REQUIRED" | "MISSING_KICKOFF" | "INCOMPLETE_SCORE"
    | "UNSUPPORTED_STATUS" | "IDENTITY_CONFLICT" | "PROTECTED_MATCH";

export interface CalendarImportResultDTO {
    competitionId: number;
    season: number;
    created: number;
    updated: number;
    unchanged: number;
    pending: { externalMatchId: number; reason: ImportIssueReason; teams: PendingTeamDTO[] }[];
}

export interface TeamLinkResultDTO {
    teamId: number;
    status: "LINKED";
}

export interface MappingResetPreviewDTO {
    competitionId: number;
    competitionName: string;
    provider: "FOOTBALL_DATA";
    competitionCode: string;
    confirmationToken: string;
    importedMatchIds: number[];
    detachableTeams: Record<string, string>;
}
