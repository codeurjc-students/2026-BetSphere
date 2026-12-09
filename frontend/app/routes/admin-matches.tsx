import { Form, Link, useNavigation, useRevalidator } from "react-router";
import type { Route } from "./+types/admin-matches";
import { requireAdmin } from "../services/auth-guards";
import { getMatchesPage } from "../services/match-service";
import { throwRouteResponse } from "../services/api-client";
import { scoreSummary, statusLabels } from "../services/match-lifecycle";
import { formatDateTime } from "../services/format-date";
import type { MatchStatus } from "../dtos/MatchScoreDTO";

export async function clientLoader(args: Route.ClientLoaderArgs) {
    await requireAdmin(args);
    const url = new URL(args.request.url);
    const query = url.searchParams.get("q") ?? "";
    const status = url.searchParams.get("status") ?? "";
    const requestedPage = Number(url.searchParams.get("page") ?? 0);
    const page = Number.isSafeInteger(requestedPage) && requestedPage >= 0 ? requestedPage : 0;
    try {
        const matches = await getMatchesPage(page, 10, { query, status, signal: args.request.signal });
        return { matches, query, status };
    } catch (error) {
        throwRouteResponse(error, "Could not load match operations.");
    }
}

export default function MatchOperationsPage({ loaderData }: Route.ComponentProps) {
    const { matches, query, status } = loaderData;
    const navigation = useNavigation();
    const revalidator = useRevalidator();
    const loading = navigation.state !== "idle" || revalidator.state !== "idle";
    const pageLink = (page: number) => `?${new URLSearchParams({ q: query, status, page: String(page) })}`;

    return <main className="container-xl arena-page match-operations" aria-busy={loading}>
        <Link className="back-link" to="/admin">Admin Panel</Link>
        <header className="arena-hero my-3">
            <div className="eyebrow">Matchday desk</div>
            <h1 className="page-title">Scores &amp; synchronization</h1>
            <p className="muted mb-0">Find a match to update its score or status, synchronize provider data, or pause and resume updates.</p>
        </header>
        <section className="surface-card" aria-label="Find a match">
            <Form method="get" className="row g-3 align-items-end" key={`${query}-${status}`}>
                <div className="col-md-6"><label className="form-label" htmlFor="operations-query">Team or player</label>
                    <input className="form-control" id="operations-query" name="q" type="search" defaultValue={query} placeholder="Find a team or player" /></div>
                <div className="col-md-3"><label className="form-label" htmlFor="operations-status">Status</label>
                    <select className="form-select" id="operations-status" name="status" defaultValue={status}>
                        <option value="">All statuses</option>
                        {Object.entries(statusLabels).filter(([value]) => value !== "LIVE").map(([value, label]) => <option key={value} value={value}>{value === "SCHEDULED" ? "Upcoming" : label}</option>)}
                    </select></div>
                <div className="col-md-3 d-flex gap-2"><button className="btn btn-brand" disabled={loading}>Search</button>
                    <button className="btn btn-outline-light" type="button" disabled={loading} onClick={() => revalidator.revalidate()}>Refresh</button></div>
            </Form>
        </section>
        <div className="d-flex justify-content-between align-items-center gap-2 my-4">
            <h2 className="section-title mb-0">Events</h2><span className="muted" role="status">{loading ? "Loading matches…" : `${matches.totalElements} matches`}</span>
        </div>
        {matches.content.length ? <div className="operations-list">{matches.content.map((match) =>
            <Link className="surface-card operations-event" to={`/admin/matches/${match.id}`} key={match.id}>
                <div><time className="muted small" dateTime={match.matchDate}>{formatDateTime(match.matchDate)}</time>
                    <h3 className="h5 mt-2 mb-1">{match.homeTeam} <span className="muted">vs</span> {match.awayTeam}</h3>
                    <span className="match-status">{statusLabels[match.gameStatus as MatchStatus] ?? match.gameStatus}</span></div>
                <div className="operations-event-result"><strong aria-label="Score">{scoreSummary(match.score)}</strong><span>Score, status &amp; synchronization →</span></div>
            </Link>)}</div> : <div className="empty-panel"><p>No matches found.</p><Link className="text-link" to="/admin/matches">Clear filters</Link></div>}
        <nav className="d-flex flex-wrap justify-content-between align-items-center gap-3 mt-4" aria-label="Match pages">
            {matches.number > 0 ? <Link className="btn btn-outline-light" to={pageLink(matches.number - 1)}>Previous</Link> : <span />}
            <span className="muted">Page {matches.number + 1} of {Math.max(matches.totalPages, 1)}</span>
            {!matches.last ? <Link className="btn btn-outline-light" to={pageLink(matches.number + 1)}>Next</Link> : <span />}
        </nav>
    </main>;
}
