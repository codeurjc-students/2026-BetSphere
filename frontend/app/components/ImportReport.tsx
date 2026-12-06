import { useCallback, useEffect, useState } from "react";
import { Link, useFetcher } from "react-router";
import type { CalendarImportResultDTO, ImportIssueReason, PendingTeamDTO } from "../dtos/CalendarImportDTO";
import type { TeamDTO } from "../dtos/TeamDTO";

export function ImportFeedback({ data }: { data: { ok: boolean; message: string } | undefined }) {
    return data ? <p className={`import-feedback ${data.ok ? "is-success" : "is-error"}`} role={data.ok ? "status" : "alert"}>{data.message}</p> : null;
}

const reasons: Record<ImportIssueReason, string> = {
    TEAM_REVIEW_REQUIRED: "Team identity needs confirmation",
    MISSING_KICKOFF: "Kick-off time unavailable",
    INCOMPLETE_SCORE: "Incomplete final score",
    UNSUPPORTED_STATUS: "Match status cannot be imported",
    IDENTITY_CONFLICT: "Existing match has different participants or competition",
    PROTECTED_MATCH: "Existing match is protected from this update",
};

function TeamResolution({ team, teams, competitionId, busy, onLinked }: { team: PendingTeamDTO; teams: TeamDTO[]; competitionId: number; busy: boolean; onLinked: (externalTeamId: string) => void }) {
    const fetcher = useFetcher<{ ok: boolean; message: string }>();
    const candidates = teams.filter((item) => team.candidateTeamIds.includes(item.id));
    const others = teams.filter((item) => !team.candidateTeamIds.includes(item.id));
    const linked = fetcher.data?.ok === true;
    useEffect(() => {
        if (linked) onLinked(team.externalTeamId);
    }, [linked, onLinked, team.externalTeamId]);
    const selectId = `import-team-${team.externalTeamId}`;
    return <article className="import-team-review">
        <div className="import-team-heading"><h4>{team.name}</h4><span className="import-tag">{linked ? "Linked" : "Review needed"}</span></div>
        <p className="muted small import-external-id">External ID: {team.externalTeamId}</p>
        {linked ? <ImportFeedback data={fetcher.data} /> : <fetcher.Form method="post">
            <input type="hidden" name="intent" value="link" /><input type="hidden" name="competitionId" value={competitionId} />
            <input type="hidden" name="externalTeamId" value={team.externalTeamId} />
            <label className="form-label" htmlFor={selectId}>Link {team.name} to an existing team</label>
            <div className="import-link-controls"><select className="form-select" id={selectId} name="teamId" required defaultValue="" disabled={busy}>
                <option value="" disabled>Select a team…</option>
                {candidates.length > 0 && <optgroup label="Suggested matches">{candidates.map((item) => <option key={item.id} value={item.id}>{item.name} · {item.country || "No country"} · #{item.id}</option>)}</optgroup>}
                {others.length > 0 && <optgroup label="Other existing teams">{others.map((item) => <option key={item.id} value={item.id}>{item.name} · {item.country || "No country"} · #{item.id}</option>)}</optgroup>}
            </select><button className="btn btn-outline-light" disabled={busy} type="submit">Confirm link</button></div>
            <ImportFeedback data={fetcher.data} />
        </fetcher.Form>}
    </article>;
}

export function ImportReport({ result, teams, busy, onRetry }: { result: CalendarImportResultDTO; teams: TeamDTO[]; busy: boolean; onRetry: () => void }) {
    const [confirmedIds, setConfirmedIds] = useState<Set<string>>(() => new Set());
    const confirmTeam = useCallback((externalTeamId: string) => {
        setConfirmedIds((current) => current.has(externalTeamId) ? current : new Set([...current, externalTeamId]));
    }, []);
    const reviewTeams = new Map<string, PendingTeamDTO>();
    for (const issue of result.pending) {
        for (const team of issue.teams) {
            const previous = reviewTeams.get(team.externalTeamId);
            reviewTeams.set(team.externalTeamId, { ...team, candidateTeamIds: [...new Set([...(previous?.candidateTeamIds ?? []), ...team.candidateTeamIds])] });
        }
    }
    return <section className="import-report" aria-labelledby="import-report-title" aria-busy={busy}>
        <div className="import-section-heading"><span className="import-step">03</span><div><p className="import-eyebrow">Last completed run · {result.season}/{result.season + 1}</p><h2 id="import-report-title">Import report</h2></div></div>
        <dl className="import-totals">{[["Created", result.created], ["Updated", result.updated], ["Unchanged", result.unchanged], ["Pending", result.pending.length]].map(([label, total]) => <div key={label}><dt>{label}</dt><dd>{total}</dd></div>)}</dl>
        {result.pending.length === 0 ? <div className="import-clear"><span aria-hidden="true">✓</span><h3>Calendar up to date</h3><p className="muted">All returned matches were processed. Repeating this import keeps existing match identities.</p><Link className="text-link" to={`/competition/${result.competitionId}`}>View competition →</Link></div> : <>
            <h3 className="import-subtitle">{reviewTeams.size ? "Confirm team identities" : "Matches needing attention"}</h3>
            <p className="muted">{reviewTeams.size ? "Suggestions are never selected automatically. Confirm the right local team, then run the import again." : "These matches were left pending. Check the source data or the existing match before retrying."}</p>
            {[...reviewTeams.values()].map((team) => <TeamResolution key={`${result.season}-${team.externalTeamId}`} team={team} teams={teams} competitionId={result.competitionId} busy={busy} onLinked={confirmTeam} />)}
            {confirmedIds.size > 0 && <p className="import-feedback" role="status">{confirmedIds.size} team {confirmedIds.size === 1 ? "link confirmed" : "links confirmed"}. The counts above belong to the last run; retry to create the pending fixtures.</p>}
            <button type="button" className="btn btn-brand import-run" disabled={busy} onClick={onRetry}>Retry pending matches</button>
            <p className="muted small mt-2">This requests the {result.season}/{result.season + 1} calendar again. Confirm all team links first to process them in one request.</p>
            <Link className="text-link" to={`/competition/${result.competitionId}?view=all`}>View saved calendar →</Link>
            <details className="import-pending"><summary>Pending matches ({result.pending.length})</summary><ul>{result.pending.map((issue) => {
                const unresolvedTeams = issue.teams.filter((team) => !confirmedIds.has(team.externalTeamId));
                const description = issue.reason === "TEAM_REVIEW_REQUIRED"
                    ? (unresolvedTeams.length ? `Link needed: ${unresolvedTeams.map((team) => team.name).join(", ")}` : "Team links confirmed — ready to retry")
                    : reasons[issue.reason] ?? issue.reason;
                return <li key={`${issue.externalMatchId}-${issue.reason}`}><span>Match #{issue.externalMatchId}</span><span className="muted">{description}</span></li>;
            })}</ul></details>
        </>}
    </section>;
}
