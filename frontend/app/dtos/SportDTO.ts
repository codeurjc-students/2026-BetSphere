import type { CompetitionDTO } from "./CompetitionDTO";
import type { ScoreRule } from "./MatchScoreDTO";

export interface SportDTO{
    id: number,
    name: string,
    iconUrl: string | null;
    competitions: CompetitionDTO[];
    scoreRule: ScoreRule | null;
}
