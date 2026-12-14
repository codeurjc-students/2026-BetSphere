import { useState } from "react";
import type { TeamDTO } from "../dtos/TeamDTO";
import type { TeamStatisticsDTO } from "../dtos/TeamStatisticsDTO";
import { seasonLabel, statisticsMetrics } from "../services/statistics-display";

export default function MatchTeamComparison({ home, away, competitionName, season, football, data, failed, busy, onRetry }: {
  home: TeamDTO; away: TeamDTO; competitionName: string;
  season?: number | null; football: boolean; data: TeamStatisticsDTO[] | null; failed: boolean; busy: boolean; onRetry: () => void;
}) {
  const [metric, setMetric] = useState<"wins" | "goalsFor" | "goalsAgainst">("wins");
  if (!football || season == null) return <section className="comparison-panel"><h2 className="section-title">Team comparison</h2>
    <p className="muted mb-0">{!football ? "Season statistics for this sport are unavailable." : "Season statistics are unavailable until this match has an assigned season."}</p></section>;
  if (busy) return <p role="status">Loading team comparison…</p>;
  if (failed) return <div role="alert">Could not load team comparison. <button type="button" className="btn btn-outline-light btn-sm" onClick={onRetry}>Retry comparison</button></div>;
  if (!data) return null;
  const maximum = Math.max(...data.map(row => row[metric] ?? 0), 1);
  return <>
    <section className="comparison-panel">
      <h2 className="section-title">Team comparison</h2>
      <p className="muted">{competitionName} · {seasonLabel(season)} · Completed matches saved in BetSphere</p>
      <div className="segmented" role="group" aria-label="Comparison metric">
        {([['wins', 'Wins'], ['goalsFor', 'Goals for'], ['goalsAgainst', 'Goals against']] as const).map(([field, label]) =>
          <button type="button" key={field} aria-pressed={metric === field} onClick={() => setMetric(field)}>{label}</button>)}
      </div>
      <div aria-live="polite">{[home, away].map((team, index) => <div className="comparison-row" key={team.id}>
        <span>{team.name}</span><strong>{data[index].hasResults ? data[index][metric] : "—"}</strong>
        {data[index].hasResults && <progress aria-label={team.name} max={maximum} value={data[index][metric] ?? 0} />}
      </div>)}</div>
      {data.some(row => !row.hasResults) && <p className="muted small">A team without completed results is shown as unavailable.</p>}
    </section>
    <details className="data-disclosure"><summary>Full season statistics</summary><div className="table-responsive">
      <table className="table season-table"><thead><tr><th scope="col">Metric</th><th scope="col">{home.name}</th><th scope="col">{away.name}</th></tr></thead>
        <tbody>{statisticsMetrics.map(([label, field]) => <tr key={field}><th scope="row">{label}</th>
          {data.map(row => <td key={row.teamId}>{row.hasResults ? row[field] : "—"}</td>)}
        </tr>)}</tbody></table></div>
      <p className="muted small">Season coverage may be incomplete. Detailed match metrics are unavailable.</p>
    </details>
  </>;
}
