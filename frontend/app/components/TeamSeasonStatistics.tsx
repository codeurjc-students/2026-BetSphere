import { useId, type ChangeEvent } from "react";
import { Form, useLocation, useNavigation, useRevalidator, useSubmit } from "react-router";
import type { clientLoader } from "../routes/team";
import { seasonLabel, selectedStatisticsScope, statisticsMetrics } from "../services/statistics-display";

export default function TeamSeasonStatistics({ statistics }: { statistics: Awaited<ReturnType<typeof clientLoader>>["statistics"] }) {
  const id = useId();
  const submit = useSubmit();
  const navigation = useNavigation();
  const location = useLocation();
  const revalidator = useRevalidator();
  const pending = navigation.location?.pathname === location.pathname ? navigation.location : undefined;
  const busy = Boolean(pending) || revalidator.state !== "idle";
  const { scopes, data, failed } = statistics;
  const { competitionId, season } = pending ? selectedStatisticsScope(scopes, new URLSearchParams(pending.search)) : statistics;
  const competitions = [...new Map(scopes.map(scope => [scope.competitionId, scope.competitionName])).entries()];
  const seasons = scopes.filter(scope => scope.competitionId === competitionId).map(scope => scope.season).sort((a, b) => b - a);

  function changeFilter(event: ChangeEvent<HTMLSelectElement>) {
    const fields = new FormData(event.currentTarget.form!);
    if (event.currentTarget.name === "competitionId") {
      const next = selectedStatisticsScope(scopes, new URLSearchParams({ competitionId: event.currentTarget.value }));
      if (next.season !== undefined) fields.set("season", String(next.season));
    }
    void submit(fields, { method: "get", preventScrollReset: true });
  }

  return <section aria-labelledby={`${id}-title`} aria-busy={busy}>
    <div className="section-heading"><h2 id={`${id}-title`} className="section-title">Season performance</h2></div>
    {failed && <div role="alert">Could not load statistics. <button className="btn btn-outline-light btn-sm" type="button"
      disabled={busy} onClick={() => void revalidator.revalidate()}>Retry statistics</button></div>}
    {scopes.length === 0 ? !failed && <p className="muted">No competition and season statistics are available yet.</p>
      : <>
        <Form method="get" preventScrollReset className="row g-3 mb-3">
          {[...new URLSearchParams(location.search)].filter(([name]) => !["competitionId", "season"].includes(name)).map(([name, value], index) =>
            <input key={`${name}-${index}`} type="hidden" name={name} value={value} />)}
          <div className="col-sm-8"><label className="form-label" htmlFor={`${id}-competition`}>Competition</label>
            <select className="form-select" name="competitionId" id={`${id}-competition`} value={competitionId} onChange={changeFilter}>
              {competitions.map(([value, name]) => <option key={value} value={value}>{name}</option>)}
            </select></div>
          <div className="col-sm-4"><label className="form-label" htmlFor={`${id}-season`}>Season</label>
            <select className="form-select" name="season" id={`${id}-season`} value={season} onChange={changeFilter}>
              {seasons.map(value => <option key={value} value={value}>{seasonLabel(value)}</option>)}
            </select></div>
        </Form>
        {busy ? <p role="status">Loading statistics…</p>
          : failed ? null
          : !data?.supported ? <p className="muted">Statistics for this sport are unavailable.</p>
          : !data.hasResults ? <p className="muted">No completed results are available for this competition and season.</p>
          : <div className="season-stats" aria-live="polite">{statisticsMetrics.map(([label, field]) => <div className="season-stat" key={field}>
              <div className="stat-card"><strong>{data[field] ?? "—"}</strong><span>{label}</span></div>
            </div>)}</div>}
        <p className="muted small mt-3">Based on completed matches saved in BetSphere. Season coverage may be incomplete.</p>
      </>}
  </section>;
}
