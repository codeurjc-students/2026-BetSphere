import type { MatchScoreDTO } from "../dtos/MatchScoreDTO";
import { scoreSummary } from "../services/match-lifecycle";

export default function MatchScore({ score }: { score: MatchScoreDTO | null }) {
    return <div className="match-score-block">
        <strong className="match-score-display" aria-label={score ? `Score ${scoreSummary(score)}` : "Versus"}>{scoreSummary(score)}</strong>
        {Boolean(score?.sets?.length) && <ol className="match-set-results" aria-label="Set scores">
            {score!.sets.map((set, index) => <li key={index} aria-label={`Set ${index + 1}: ${set.homeGames} to ${set.awayGames}, ${set.completed ? "completed" : "in progress"}`}>
                <span>{set.homeGames}–{set.awayGames}{!set.completed && <span aria-hidden="true">*</span>}</span>
            </li>)}
        </ol>}
    </div>;
}
