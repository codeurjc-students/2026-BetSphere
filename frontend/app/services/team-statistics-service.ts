import { apiFetch } from "./api-client";
import type { TeamStatisticsDTO, TeamStatisticsScopeDTO } from "../dtos/TeamStatisticsDTO";
import type { MatchViewDTO } from "../dtos/MatchViewDTO";

export async function getTeamStatistics(teamId: number, competitionId: number, season: number, signal?: AbortSignal): Promise<TeamStatisticsDTO> {
  const query = new URLSearchParams({ competitionId: String(competitionId), season: String(season) });
  const response = await apiFetch(`/api/v1/teams/${teamId}/statistics?${query}`, { signal });
  return response.json();
}
export async function getStatisticsScopes(teamId: number, signal?: AbortSignal): Promise<TeamStatisticsScopeDTO[]> {
  const response = await apiFetch(`/api/v1/teams/${teamId}/statistics/scopes`, { signal });
  return response.json();
}

export async function getBackfillSeasons(competitionId: number, signal?: AbortSignal): Promise<number[]> {
  const response = await apiFetch(`/api/v1/admin/statistics/seasons?competitionId=${competitionId}`, { signal });
  return response.json();
}

export async function backfillStatistics(competitionId: number, season: number, afterId: number, signal?: AbortSignal): Promise<{
  processed: number; nextAfterId: number; hasMore: boolean;
}> {
  const query = new URLSearchParams({ competitionId: String(competitionId), season: String(season), afterId: String(afterId), limit: "100" });
  const response = await apiFetch(`/api/v1/admin/statistics/backfill?${query}`, { method: "POST", signal });
  return response.json();
}

export async function getMatchStatistics(match: MatchViewDTO, signal: AbortSignal) {
  if (match.scoreRule !== "FOOTBALL" || match.season == null || !match.homeTeam || !match.awayTeam || !match.competition) {
    return { data: null, failed: false };
  }
  try {
    const data = await Promise.all([
      getTeamStatistics(match.homeTeam.id, match.competition.id, match.season, signal),
      getTeamStatistics(match.awayTeam.id, match.competition.id, match.season, signal),
    ]);
    return { data, failed: false };
  } catch (error) {
    if (signal.aborted) throw error;
    return { data: null, failed: true };
  }
}
