import type { TeamStatisticsScopeDTO } from "../dtos/TeamStatisticsDTO";

export const statisticsMetrics = [
  ["Matches played", "totalMatches"], ["Wins", "wins"], ["Draws", "draws"], ["Losses", "losses"],
  ["Goals for", "goalsFor"], ["Goals against", "goalsAgainst"], ["Goal difference", "goalDifference"],
] as const;
export const seasonLabel = (year: number) => `${year}/${String(year + 1).slice(-2)}`;
export function selectedStatisticsScope(scopes: TeamStatisticsScopeDTO[], filters: URLSearchParams) {
  const requestedCompetition = Number(filters.get("competitionId"));
  const competitionId = scopes.some(scope => scope.competitionId === requestedCompetition) ? requestedCompetition : scopes[0]?.competitionId;
  const seasons = scopes.filter(scope => scope.competitionId === competitionId).map(scope => scope.season).sort((a, b) => b - a);
  const requestedSeason = Number(filters.get("season"));
  return { competitionId, season: seasons.includes(requestedSeason) ? requestedSeason : seasons[0] };
}
