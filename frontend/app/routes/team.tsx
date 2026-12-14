import { Link } from "react-router";
import type { Route } from "./+types/team";
import { getTeam } from "../services/team-service";
import { getCompetitions } from "../services/competition-service";
import FixtureSchedule from "../components/FixtureSchedule";
import TeamSeasonStatistics from "../components/TeamSeasonStatistics";
import { getStatisticsScopes, getTeamStatistics } from "../services/team-statistics-service";
import { selectedStatisticsScope } from "../services/statistics-display";

export async function clientLoader({ params, request }: Route.ClientLoaderArgs) {
  const id = Number(params.id);
  if (!Number.isInteger(id) || id <= 0) throw new Response("Invalid team id", { status: 400 });
  const [team, competitions] = await Promise.all([getTeam(id, request.signal), getCompetitions(request.signal)]);
  const competition = competitions.find((row) => row.teams.some((entry) => entry.id === id));
  const matches = competitions.flatMap((row) => row.matches)
    .filter((match) => match.homeTeamId === id || match.awayTeamId === id);
  const filters = new URL(request.url).searchParams;
  const statistics = { scopes: [] as Awaited<ReturnType<typeof getStatisticsScopes>>, competitionId: undefined as number | undefined,
    season: undefined as number | undefined, data: null as Awaited<ReturnType<typeof getTeamStatistics>> | null, failed: false };
  try {
    statistics.scopes = await getStatisticsScopes(id, request.signal);
    Object.assign(statistics, selectedStatisticsScope(statistics.scopes, filters));
    if (statistics.competitionId !== undefined && statistics.season !== undefined) {
      statistics.data = await getTeamStatistics(id, statistics.competitionId, statistics.season, request.signal);
    }
  } catch (error) {
    if (request.signal.aborted) throw error;
    statistics.failed = true;
  }
  return { team, competition, matches, statistics };
}

export default function TeamPage({ loaderData: data }: Route.ComponentProps) {
  const { team, competition, matches = [] } = data;
  return (
    <main className="container-xl arena-page">
      <Link to={competition ? `/competition/${competition.id}` : "/"} className="back-link">{competition?.name ?? "Sports"}</Link>
      <div className="arena-hero club-hero mt-3">
        <div className="d-flex align-items-center gap-3">
          {team.logoUrl ? <img className="team-avatar" src={team.logoUrl} alt={`${team.name} logo`} /> : <div className="team-avatar">{team.name.slice(0, 1)}</div>}
          <div>
            <div className="eyebrow">Team</div>
            <h1 className="page-title h2 mb-1">{team.name}</h1>
            <p className="muted mb-0">{team.country}</p>
          </div>
        </div>
      </div>
      <TeamSeasonStatistics statistics={data.statistics} />
      <section className="mt-5" aria-labelledby="team-calendar-title">
        <div className="section-heading"><h2 className="section-title" id="team-calendar-title">Team calendar</h2></div>
        <p className="muted">Saved fixtures across this team’s competitions. Choose a day or open All dates to browse upcoming matches and results.</p>
        <FixtureSchedule key={team.id} matches={matches} refreshMatches={async signal => (await getCompetitions(signal)).flatMap(row => row.matches).filter(row => row.homeTeamId === team.id || row.awayTeamId === team.id)} />
      </section>
    </main>
  );
}
