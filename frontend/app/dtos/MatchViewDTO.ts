import type { MatchSyncDTO } from "./MatchSyncDTO";
import type { CompetitionSummaryDTO } from "./CompetitionSummaryDTO";
import type { TeamDTO } from "./TeamDTO";
import type { MatchScoreDTO, ScoreRule } from "./MatchScoreDTO";

export interface MatchViewDTO {
    season?: number | null;
    synchronization?: MatchSyncDTO | null;
    id: number;
    homeTeam: TeamDTO | null;
    awayTeam: TeamDTO | null;
    homeTeamName: string | null;
    awayTeamName: string | null;
    matchDate: string;
    homeOdds: number | null;
    drawOdds: number | null;
    awayOdds: number | null;
    gameStatus: string;
    competition: CompetitionSummaryDTO | null;
    score: MatchScoreDTO | null;
    scoreRule: ScoreRule | null;
    bestOfSets: number | null;
    finishedAt: string | null;
    lastModifiedBy: string | null;
    lastModifiedAt: string | null;
}
