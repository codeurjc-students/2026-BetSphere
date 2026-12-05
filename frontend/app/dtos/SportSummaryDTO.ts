
import type { ScoreRule } from "./MatchScoreDTO";

export interface SportSummaryDTO {
    id: number;
    name: string;
    iconUrl: string | null;
    scoreRule: ScoreRule | null;
}
