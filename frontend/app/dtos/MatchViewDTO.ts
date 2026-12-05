import type { CompetitionSummaryDTO } from "./CompetitionSummaryDTO";
import type { TeamDTO } from "./TeamDTO";
import type { MatchScoreDTO, ScoreRule } from "./MatchScoreDTO";

export interface MatchViewDTO {
    id: number;
    homeTeam: TeamDTO;
    awayTeam: TeamDTO;
    matchDate: string;
    homeOdds: number | null;
    drawOdds: number | null;
    awayOdds: number | null;
    gameStatus: string;
    competition: CompetitionSummaryDTO;
    score: MatchScoreDTO | null;
    scoreRule: ScoreRule | null;
    bestOfSets: number | null;
    finishedAt: string | null;
    lastModifiedBy: string | null;
    lastModifiedAt: string | null;
}
