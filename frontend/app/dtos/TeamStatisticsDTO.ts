export interface TeamStatisticsDTO {
  teamId: number;
  competitionId: number;
  season: number;
  supported: boolean;
  hasResults: boolean;
  totalMatches: number | null;
  wins: number | null;
  draws: number | null;
  losses: number | null;
  goalsFor: number | null;
  goalsAgainst: number | null;
  goalDifference: number | null;
  goalsForPerMatch: number | null;
  goalsAgainstPerMatch: number | null;
}
export interface TeamStatisticsScopeDTO { competitionId: number; competitionName: string; season: number }
