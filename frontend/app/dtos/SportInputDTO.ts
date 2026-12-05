import type { ScoreRule } from "./MatchScoreDTO";

export interface SportInputDTO{
    name: string,
    iconUrl?: string | null;
    scoreRule?: ScoreRule | null;
}
