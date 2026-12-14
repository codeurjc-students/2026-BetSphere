import { Form, Link, useFetcher, useNavigation, useSubmit } from "react-router";
import type { Route } from "./+types/admin-statistics";
import { requireAdmin } from "../services/auth-guards";
import { getCompetitionOptions } from "../services/competition-service";
import { backfillStatistics, getBackfillSeasons } from "../services/team-statistics-service";
import { seasonLabel } from "../services/statistics-display";

export async function clientLoader(args: Route.ClientLoaderArgs) {
  await requireAdmin(args);
  const competitions = (await getCompetitionOptions()).filter(row => row.sport.scoreRule === "FOOTBALL");
  const filters = new URL(args.request.url).searchParams;
  const competition = competitions.find(row => String(row.id) === filters.get("competitionId")) ?? competitions[0];
  const seasons = competition ? await getBackfillSeasons(competition.id, args.request.signal) : [];
  const requestedSeason = Number(filters.get("season"));
  return { competitions, competition, seasons, season: seasons.includes(requestedSeason) ? requestedSeason : seasons[0] };
}

export async function clientAction({ request }: Route.ClientActionArgs) {
  await requireAdmin({ request });
  const fields = await request.formData();
  const competitionId = Number(fields.get("competitionId"));
  const season = Number(fields.get("season"));
  let nextAfterId = Number(fields.get("afterId") ?? 0);
  let processed = Number(fields.get("processed") ?? 0);
  if (!Number.isSafeInteger(competitionId) || competitionId <= 0 || !Number.isInteger(season) || season < 1000 || season > 9999
      || !Number.isSafeInteger(nextAfterId) || nextAfterId < 0 || !Number.isSafeInteger(processed) || processed < 0) {
    return { processed: 0, nextAfterId: 0, complete: false, error: "Choose a valid competition and saved season." };
  }
  try {
    let hasMore;
    do {
      request.signal.throwIfAborted();
      const batch = await backfillStatistics(competitionId, season, nextAfterId, request.signal);
      if (batch.hasMore && batch.nextAfterId <= nextAfterId) throw new Error("The backfill did not advance. Please try again.");
      processed += batch.processed;
      nextAfterId = batch.nextAfterId;
      hasMore = batch.hasMore;
    } while (hasMore);
    return { processed, nextAfterId, complete: true, error: null };
  } catch (error) {
    if (request.signal.aborted) throw error;
    return { processed, nextAfterId, complete: false, error: error instanceof Error ? error.message : "Could not process saved results." };
  }
}

function Backfill({ competitionId, season }: { competitionId: number; season: number }) {
  const fetcher = useFetcher<typeof clientAction>();
  const navigation = useNavigation();
  const busy = fetcher.state !== "idle";
  const retry = fetcher.data && !fetcher.data.complete ? fetcher.data : undefined;
  return <section className="surface-card mt-4" aria-labelledby="backfill-title" aria-busy={busy}>
    <h2 className="section-title" id="backfill-title">Process saved results</h2>
    <p>Update team statistics from matches already saved in this competition and season. Existing contributions are checked to avoid counting a result twice.</p>
    <p className="muted">Only completed football results with linked teams and a valid score contribute. Matches without a saved season are excluded. This does not import fixtures or contact the provider.</p>
    <fetcher.Form method="post">
      <input type="hidden" name="competitionId" value={competitionId} /><input type="hidden" name="season" value={season} />
      <input type="hidden" name="afterId" value={retry?.nextAfterId ?? 0} /><input type="hidden" name="processed" value={retry?.processed ?? 0} />
      <button className="btn btn-brand" type="submit" disabled={busy || navigation.state !== "idle"}>
        {busy ? "Processing saved matches…" : retry ? "Retry backfill" : "Backfill statistics"}
      </button>
    </fetcher.Form>
    {busy ? <p className="muted mt-3" role="status">Processing batches of up to 100 matches. Keep this page open until the report appears.</p>
      : fetcher.data?.complete ? <p className="mt-3 mb-0" role="status">Backfill completed. {fetcher.data.processed} saved matches processed.</p>
      : fetcher.data?.error && <div className="alert alert-danger mt-3 mb-0" role="alert">{fetcher.data.error} {fetcher.data.processed} matches processed so far. Retry continues after the last completed batch.</div>}
  </section>;
}

export default function StatisticsBackfill({ loaderData: data }: Route.ComponentProps) {
  const submit = useSubmit();
  const navigation = useNavigation();
  const busy = navigation.state !== "idle";
  return <main className="container-xl arena-page">
    <Link className="back-link" to="/admin">Administration</Link>
    <header className="arena-hero my-3"><div className="eyebrow">Saved results</div><h1 className="page-title">Statistics backfill</h1>
      <p className="muted mb-0">Choose a competition and a season already stored in BetSphere.</p></header>
    {data.competitions.length === 0 ? <p>No football competitions are available.</p> : <>
      <Form method="get" className="row g-3" preventScrollReset>
        <div className="col-md-8"><label className="form-label" htmlFor="backfill-competition">Competition</label>
          <select className="form-select" id="backfill-competition" name="competitionId" value={data.competition?.id} disabled={busy}
            onChange={event => { const fields = new FormData(event.currentTarget.form!); fields.delete("season"); void submit(fields, { method: "get", preventScrollReset: true }); }}>
            {data.competitions.map(row => <option key={row.id} value={row.id}>{row.name}</option>)}
          </select></div>
        <div className="col-md-4"><label className="form-label" htmlFor="backfill-season">Season</label>
          <select className="form-select" id="backfill-season" name="season" value={data.season ?? ""} disabled={busy || data.seasons.length === 0}
            onChange={event => void submit(event.currentTarget.form, { method: "get", preventScrollReset: true })}>
            {data.seasons.length === 0 && <option value="">No saved seasons</option>}
            {data.seasons.map(year => <option key={year} value={year}>{seasonLabel(year)}</option>)}
          </select></div>
      </Form>
      {busy && <p role="status" className="mt-3">Loading saved seasons…</p>}
      {data.competition && data.season !== undefined ? <Backfill key={`${data.competition.id}:${data.season}`} competitionId={data.competition.id} season={data.season} />
        : <p className="muted mt-4">No matches with a saved season are available in this competition. Backfill does not assign a season to older matches.</p>}
    </>}
  </main>;
}
