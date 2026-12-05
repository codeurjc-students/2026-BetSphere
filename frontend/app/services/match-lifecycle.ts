import type { MatchScoreDTO, MatchStatus } from "../dtos/MatchScoreDTO";

export const statusLabels: Record<MatchStatus, string> = {
    SCHEDULED: "Scheduled", PLAYING: "Live", LIVE: "Live", POSTPONED: "Postponed",
    FINISHED: "Finished", CANCELLED: "Cancelled",
};

export function nextMatchStatuses(status: string): MatchStatus[] {
    switch (status) {
        case "SCHEDULED": return ["PLAYING", "FINISHED", "POSTPONED", "CANCELLED"];
        case "PLAYING": case "LIVE": return ["FINISHED", "POSTPONED", "CANCELLED"];
        case "POSTPONED": return ["SCHEDULED", "CANCELLED"];
        default: return [];
    }
}

export function scoreSummary(score: MatchScoreDTO | null | undefined): string {
    if (!score) return "VS";
    if (!score.sets?.length) return `${score.homeTotal} – ${score.awayTotal}`;
    const home = score.sets.filter((set) => set.completed && set.homeGames > set.awayGames).length;
    const away = score.sets.filter((set) => set.completed && set.awayGames > set.homeGames).length;
    return `${home} – ${away}`;
}
