import { setMatchSyncPaused, synchronizeMatch } from "../services/match-sync-service";
import MatchSynchronization from "../components/MatchSynchronization";
import { useEffect, useState } from "react";
import { Link, useFetcher, useRevalidator } from "react-router";
import type { Route } from "./+types/admin-match";
import type { MatchViewDTO } from "../dtos/MatchViewDTO";
import type { MatchStatus, SetScoreDTO } from "../dtos/MatchScoreDTO";
import { requireAdmin } from "../services/auth-guards";
import { getMatchById, updateMatchScore, updateMatchStatus } from "../services/match-service";
import { nextMatchStatuses, scoreSummary, statusLabels } from "../services/match-lifecycle";
import { formatDateTime } from "../services/format-date";
function matchId(id: string | undefined) {
    const value = Number(id);
    if (!Number.isSafeInteger(value) || value <= 0) throw new Response("Invalid match id", { status: 400 });
    return value;
}

export async function clientLoader(args: Route.ClientLoaderArgs) {
    await requireAdmin(args);
    return { match: await getMatchById(matchId(args.params.id)) };
}

function nonNegativeInteger(value: FormDataEntryValue | null) {
    if (typeof value !== "string" || !/^\d+$/.test(value) || !Number.isSafeInteger(Number(value))) {
        throw new Error("Scores must be whole, non-negative numbers.");
    }
    return Number(value);
}

export async function clientAction(args: Route.ClientActionArgs) {
    await requireAdmin(args);
    const id = matchId(args.params.id);
    const data = await args.request.formData();
    try {
        if (data.get("intent") === "sync") {
            const [result] = await synchronizeMatch(id);
            if (!result || result.matchId !== id) throw new Error("The synchronization response did not match this match.");
            const messages: Record<string, string> = {
                UPDATED: "Match synchronized.", UNCHANGED: "Already up to date. Synchronization confirmed.",
                PAUSED: "Synchronization is paused. Resume it before synchronizing.",
                MISSING_FROM_FEED: "The provider did not return this match. The saved score was preserved.",
                CONFLICT: "The provider data conflicts with this match. The saved score was preserved.",
                WRITE_FAILED: "Could not save provider data. Try again later.",
                UNSUPPORTED_STATUS: "The provider status is not supported. The saved score was preserved.",
                INCOMPLETE_SCORE: "The provider score is incomplete. The saved score was preserved.",
            };
            return { ok: ["UPDATED", "UNCHANGED"].includes(result.outcome), message: messages[result.outcome] ?? "Synchronization could not be completed. The saved score was preserved." };
        }
        if (data.get("intent") === "pause-sync" || data.get("intent") === "resume-sync") {
            const paused = data.get("intent") === "pause-sync";
            await setMatchSyncPaused(id, paused);
            return { ok: true as const, message: paused ? "Synchronization paused. You can now correct the match." : "Synchronization resumed. Future updates may replace manual corrections." };
        }
        if (data.get("intent") === "status") {
            const gameStatus = String(data.get("gameStatus")) as MatchStatus;
            if (!Object.hasOwn(statusLabels, gameStatus)) throw new Error("Choose a match status.");
            await updateMatchStatus(id, { gameStatus });
            return { ok: true as const, message: "Match status updated." };
        }
        if (data.get("intent") !== "score") throw new Error("Unknown match action.");
        if (data.get("scoreRule") === "TENNIS") {
            const bestOfSets = Number(data.get("bestOfSets"));
            if (bestOfSets !== 3 && bestOfSets !== 5) throw new Error("Choose best of three or five sets.");
            const home = data.getAll("homeGames");
            const away = data.getAll("awayGames");
            if (!home.length || home.length > bestOfSets || home.length !== away.length) throw new Error("Check the number of sets.");
            const sets = home.map((value, index) => ({
                homeGames: nonNegativeInteger(value), awayGames: nonNegativeInteger(away[index]),
                completed: data.get(`completed-${index}`) === "on",
            }));
            await updateMatchScore(id, { bestOfSets, score: { homeTotal: null, awayTotal: null, sets } });
        } else {
            await updateMatchScore(id, { score: {
                homeTotal: nonNegativeInteger(data.get("homeTotal")), awayTotal: nonNegativeInteger(data.get("awayTotal")), sets: [],
            } });
        }
        return { ok: true as const, message: "Score saved." };
    } catch (error) {
        return { ok: false as const, message: error instanceof Error ? error.message : "Could not update the match." };
    }
}

function ScoreEditor({ match, busy, locked = false }: { match: MatchViewDTO; busy: boolean; locked?: boolean }) {
    const [sets, setSets] = useState<SetScoreDTO[]>(match.score?.sets?.length ? match.score.sets : [{ homeGames: 0, awayGames: 0, completed: false }]);
    const [bestOfSets, setBestOfSets] = useState(match.bestOfSets ?? 3);
    const homeName = match.homeTeam?.name ?? match.homeTeamName ?? "Home participant";
    const awayName = match.awayTeam?.name ?? match.awayTeamName ?? "Away participant";
    const tennis = match.scoreRule === "TENNIS";
    const unit = match.scoreRule === "BASKETBALL" ? "points" : "goals";
    const changeSet = (index: number, patch: Partial<SetScoreDTO>) => setSets((current) => current.map((set, i) => i === index ? { ...set, ...patch } : set));
    const editable = ["PLAYING", "LIVE", "FINISHED"].includes(match.gameStatus);
    return <fieldset disabled={busy || locked || !editable || !match.scoreRule}>
        <legend className="section-title">{tennis ? "Set scores" : `Score · ${unit}`}</legend>
        <input type="hidden" name="intent" value="score" /><input type="hidden" name="scoreRule" value={match.scoreRule ?? ""} />
        {tennis ? <>
            {match.score ? <><input type="hidden" name="bestOfSets" value={bestOfSets} /><p className="muted">Best of {bestOfSets} sets · first to {Math.floor(bestOfSets / 2) + 1} wins.</p></> :
                <div className="mb-3"><label className="form-label" htmlFor="match-format">Match format</label>
                    <select id="match-format" name="bestOfSets" className="form-select" value={bestOfSets} onChange={(event) => { setBestOfSets(Number(event.target.value)); setSets((current) => current.slice(0, Number(event.target.value))); }}>
                        <option value="3">Best of 3 sets</option><option value="5">Best of 5 sets</option>
                    </select><p className="muted small mt-2">Configure the tennis format in the Admin Panel before starting the match.</p></div>}
            <p className="muted small">Enter games won in each set. Mark completed sets before adding the next one. Tie-break at 6–6.</p>
            {sets.map((set, index) => <fieldset className="operations-set" key={index}>
                <legend className="h6">Set {index + 1}</legend>
                <div className="row g-3">
                    <div className="col-6"><label className="form-label" htmlFor={`set-home-${index}`}>{homeName}</label>
                        <input className="form-control" id={`set-home-${index}`} name="homeGames" type="number" min="0" max="7" step="1" required value={Number.isNaN(set.homeGames) ? "" : set.homeGames} onChange={(event) => changeSet(index, { homeGames: event.target.value === "" ? NaN : Number(event.target.value) })} /></div>
                    <div className="col-6"><label className="form-label" htmlFor={`set-away-${index}`}>{awayName}</label>
                        <input className="form-control" id={`set-away-${index}`} name="awayGames" type="number" min="0" max="7" step="1" required value={Number.isNaN(set.awayGames) ? "" : set.awayGames} onChange={(event) => changeSet(index, { awayGames: event.target.value === "" ? NaN : Number(event.target.value) })} /></div>
                </div>
                <div className="form-check mt-3"><input className="form-check-input" id={`set-completed-${index}`} type="checkbox" name={`completed-${index}`} checked={set.completed} onChange={(event) => changeSet(index, { completed: event.target.checked })} /><label className="form-check-label" htmlFor={`set-completed-${index}`}>Set {index + 1} completed</label></div>
            </fieldset>)}
            <div className="d-flex flex-wrap gap-2 mb-3">
                <button className="btn btn-outline-light" type="button" disabled={sets.length >= bestOfSets || !sets.at(-1)?.completed} onClick={() => setSets((current) => [...current, { homeGames: 0, awayGames: 0, completed: false }])}>Add set</button>
                <button className="btn btn-outline-light" type="button" disabled={sets.length <= 1} onClick={() => setSets((current) => current.slice(0, -1))}>Remove last set</button>
            </div>
        </> : <div className="row g-3 mb-4">
            <div className="col-6"><label className="form-label" htmlFor="score-home">{homeName}</label><input id="score-home" className="form-control operations-total" name="homeTotal" type="number" min="0" step="1" required defaultValue={match.score?.homeTotal ?? 0} /></div>
            <div className="col-6"><label className="form-label" htmlFor="score-away">{awayName}</label><input id="score-away" className="form-control operations-total" name="awayTotal" type="number" min="0" step="1" required defaultValue={match.score?.awayTotal ?? 0} /></div>
        </div>}
        <button className="btn btn-brand" type="submit">{busy ? "Saving…" : "Save score"}</button>
        <p className="muted small mt-3 mb-0">Saving the score does not finish the match. Update the status after confirming the result.</p>
    </fieldset>;
}

export default function MatchOperationsDetail({ loaderData }: Route.ComponentProps) {
    const { match } = loaderData;
    const [refreshVersion, setRefreshVersion] = useState(0);
    const fetcher = useFetcher<typeof clientAction>();
    const [dismissedNotice, setDismissedNotice] = useState<typeof fetcher.data>();
    useEffect(() => {
        if (!fetcher.data) return;
        const timer = window.setTimeout(() => setDismissedNotice(fetcher.data), 5000);
        return () => window.clearTimeout(timer);
    }, [fetcher.data]);
    const revalidator = useRevalidator();
    const busy = fetcher.state !== "idle" || revalidator.state !== "idle";
    const manualBusy = busy || Boolean(match.synchronization && !match.synchronization.paused);
    const nextStatuses = nextMatchStatuses(match.gameStatus);
    const formKey = `${refreshVersion}-${match.id}-${match.bestOfSets}-${JSON.stringify(match.score)}`;
    if (!match.competition || !match.homeTeam || !match.awayTeam) return <main className="container-xl arena-page">
        <Link className="back-link" to="/admin/matches">Scores &amp; synchronization</Link>
        <h1 className="page-title my-3">Complete the match record</h1>
        <p className="alert alert-warning">Assign both participants and a competition in the Admin Panel before managing this match.</p>
        <Link className="btn btn-brand" to="/admin">Open Admin Panel</Link>
    </main>;
    return <main className="container-xl arena-page match-operations">
        <Link className="back-link" to="/admin/matches">Match operations</Link>
        <header className="arena-hero my-3">
            <div className="d-flex flex-wrap justify-content-between align-items-center gap-3">
                <span className="eyebrow">{match.competition.name} · {match.competition.sport.name}</span>
                <Link className="text-link" to={`/match/${match.id}`}>View public match →</Link>
            </div>
            <h1 className="page-title mt-3">{match.homeTeam.name} <span className="muted">vs</span> {match.awayTeam.name}</h1>
            <p className="muted"><time dateTime={match.matchDate}>{formatDateTime(match.matchDate)}</time> · <span className="match-status">{statusLabels[match.gameStatus as MatchStatus] ?? match.gameStatus}</span></p>
            <div className="operations-saved-score"><strong>{scoreSummary(match.score)}</strong><span className="muted">Saved {match.scoreRule === "TENNIS" ? "sets" : "score"}</span></div>
            {match.finishedAt && <p className="muted small mt-3 mb-0">Closed at {formatDateTime(`${match.finishedAt}Z`)}</p>}
        </header>
        {fetcher.data && fetcher.data !== dismissedNotice && <div role={fetcher.data.ok ? "status" : "alert"} className={`alert ${fetcher.data.ok ? "alert-success" : "alert-danger"}`}>{fetcher.data.message}</div>}
        {match.synchronization && <section className="surface-card mb-4" aria-labelledby="sync-title">
            <h2 id="sync-title" className="section-title">Provider synchronization</h2>
            <MatchSynchronization synchronization={match.synchronization} />
            <p className="muted small">Pause synchronization before correcting the status or score. Resuming allows future provider updates to replace your corrections.</p>
            <fetcher.Form method="post"><fieldset disabled={busy} className="d-flex flex-wrap gap-2">
                <button className="btn btn-outline-light" name="intent" value={match.synchronization.paused ? "resume-sync" : "pause-sync"} type="submit">{match.synchronization.paused ? "Resume synchronization" : "Pause synchronization"}</button>
                <button className="btn btn-brand" name="intent" value="sync" type="submit" disabled={match.synchronization.paused}>Synchronize now</button>
            </fieldset></fetcher.Form>
        </section>}
        {!match.scoreRule && <div className="alert alert-warning">Configure a score format for this sport in the Admin Panel before managing its matches.</div>}
        {match.gameStatus === "CANCELLED" && <p className="alert alert-warning">This match is cancelled. Its status and score can no longer be changed.</p>}
        <div className="row g-4">
            <section className="col-lg-8"><div className="surface-card">
                {["SCHEDULED", "POSTPONED"].includes(match.gameStatus) && <p className="muted">The score can only be edited while the match is live or after it has finished. Start the event to enable scoring.</p>}
                <fetcher.Form method="post"><ScoreEditor key={formKey} match={match} busy={busy} locked={manualBusy} /></fetcher.Form>
            </div></section>
            <section className="col-lg-4"><div className="surface-card">
                <h2 className="section-title">Event status</h2>
                <p className="muted small" aria-label="Last modification">{match.lastModifiedAt && match.lastModifiedBy
                    ? <>Last modified by <strong className="text-break">{match.lastModifiedBy}</strong> · <time dateTime={`${match.lastModifiedAt}Z`}>{formatDateTime(`${match.lastModifiedAt}Z`)}</time></>
                    : "No modification information available."}</p>
                <p className="operations-current-status"><span>Current status</span><strong className="operations-status-badge" data-status={match.gameStatus}>{statusLabels[match.gameStatus as MatchStatus] ?? match.gameStatus}</strong></p>
                {nextStatuses.length ? <fetcher.Form method="post" key={`${refreshVersion}-${match.gameStatus}`}>
                    <input type="hidden" name="intent" value="status" />
                    <fieldset disabled={manualBusy}>
                        <label className="form-label" htmlFor="next-match-status">Next status</label>
                        <select id="next-match-status" className="form-select" name="gameStatus" defaultValue="" required>
                            <option value="" disabled>Choose an action…</option>
                            {nextStatuses.map((status) => <option key={status} value={status} disabled={!match.scoreRule && (status === "PLAYING" || status === "FINISHED")}>{statusLabels[status]}</option>)}
                        </select>
                        <p className="muted small mt-3">Save the final score before finishing. Finished and cancelled events cannot be reopened.</p>
                        <button className="btn btn-outline-light" type="submit">{busy ? "Updating…" : "Update status"}</button>
                    </fieldset>
                </fetcher.Form> : <p className="muted">The event is closed.{match.gameStatus === "FINISHED" && " You can still correct its final score."}</p>}
            </div><p className="muted small mt-3">This page shows the last loaded data. Refreshing replaces unsaved changes.</p>
                <button className="btn btn-outline-light" disabled={busy} onClick={async () => { await revalidator.revalidate(); setRefreshVersion((value) => value + 1); }} type="button">{revalidator.state !== "idle" ? "Refreshing…" : "Refresh match"}</button>
            </section>
        </div>

    </main>;
}
