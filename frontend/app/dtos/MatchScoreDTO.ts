export type ScoreRule = "FOOTBALL" | "BASKETBALL" | "TENNIS";

export interface SetScoreDTO {
    homeGames: number;
    awayGames: number;
    completed: boolean;
}

export interface MatchScoreDTO {
    homeTotal: number | null;
    awayTotal: number | null;
    sets: SetScoreDTO[];
}

export interface MatchScoreUpdateDTO {
    score: MatchScoreDTO;
    bestOfSets?: number | null;
}

export type MatchStatus = "SCHEDULED" | "PLAYING" | "LIVE" | "POSTPONED" | "FINISHED" | "CANCELLED";
export interface MatchStatusDTO { gameStatus: MatchStatus }
