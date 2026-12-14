import type { MatchScoreDTO, ScoreRule } from "./MatchScoreDTO";

export interface MatchDTO {
    season?: number | null;
    id: number;
    homeTeam: string;
    awayTeam: string;
    matchDate: string;
    homeOdds: number | null;
    drawOdds: number | null;
    awayOdds: number | null;
    gameStatus: string;
    homeTeamId: number | null;
    awayTeamId: number | null;
    competitionId: number | null;
    homeTeamLogoUrl?: string | null;
    awayTeamLogoUrl?: string | null;
    score: MatchScoreDTO | null;
    scoreRule: ScoreRule | null;
    bestOfSets: number | null;
    finishedAt: string | null;
}
