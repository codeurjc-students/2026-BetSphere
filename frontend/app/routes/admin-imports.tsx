import { Form, Link, useFetcher, useFetchers, useNavigation } from "react-router";
import type { Route } from "./+types/admin-imports";
import { ImportFeedback, ImportReport } from "../components/ImportReport";
import MappingCorrection, { type MappingCorrectionData } from "../components/MappingCorrection";
import type { FetcherWithComponents } from "react-router";
import { requireAdmin } from "../services/auth-guards";
import { getCompetitionOptions } from "../services/competition-service";
import { getTeams } from "../services/team-service";
import { configureCompetitionMapping, getCompetitionMapping, getMappingResetPreview, importCalendar, linkImportedTeam, resetCompetitionMapping } from "../services/calendar-import-service";
import { throwRouteResponse } from "../services/api-client";

const providerLeagues: Record<string, string> = {
    PD: "La Liga · Spain", PL: "Premier League · England", BL1: "Bundesliga · Germany",
    SA: "Serie A · Italy", FL1: "Ligue 1 · France", CL: "Champions League · Europe",
};

export async function clientLoader(args: Route.ClientLoaderArgs) {
    await requireAdmin(args);
    try {
        const competitions = (await getCompetitionOptions()).filter((competition) => competition.sport.scoreRule === "FOOTBALL");
        const selected = new URL(args.request.url).searchParams.get("competitionId");
        const competition = competitions.find((item) => String(item.id) === selected) ?? null;
        if (selected && !competition) throw new Response("Choose an existing football competition.", { status: 404 });
        const [mapping, teams] = competition
            ? await Promise.all([getCompetitionMapping(competition.id, args.request.signal), getTeams()])
            : [null, []];
        return { competitions, competition, mapping, teams };
    } catch (error) {
        if (error instanceof Response) throw error;
        throwRouteResponse(error, "Could not load calendar imports.");
    }
}

function positiveId(value: FormDataEntryValue | null) {
    if (typeof value !== "string" || !/^\d+$/.test(value) || !Number.isSafeInteger(Number(value)) || Number(value) <= 0) {
        throw new Error("Choose a valid competition or team.");
    }
    return Number(value);
}

export async function clientAction(args: Route.ClientActionArgs) {
    await requireAdmin(args);
    const data = await args.request.formData();
    try {
        const competitionId = positiveId(data.get("competitionId"));
        const intent = data.get("intent");
        if (intent === "reset-preview") {
            const resetPreview = await getMappingResetPreview(competitionId);
            return { ok: true as const, message: "Review the cleanup before confirming.", resetPreview };
        }
        if (intent === "reset") {
            const confirmationToken = String(data.get("confirmationToken") ?? "");
            const confirmedCode = String(data.get("confirmedCode") ?? "");
            if (!/^[a-f0-9]{64}$/.test(confirmationToken) || !/^[A-Z0-9]{1,100}$/.test(confirmedCode)) {
                throw new Error("Review a cleanup preview and type its provider code before confirming.");
            }
            const detachTeamIds = data.getAll("detachTeamId").map(positiveId);
            await resetCompetitionMapping(competitionId, confirmationToken, confirmedCode, detachTeamIds);
            return { ok: true as const, message: "Connection removed. Choose the correct league code to continue.", resetCompetitionId: competitionId };
        }
        if (intent === "mapping") {
            const code = String(data.get("competitionCode") ?? "").trim().toUpperCase();
            if (!/^[A-Z0-9]{1,100}$/.test(code)) throw new Error("Use a league code of up to 100 letters or numbers.");
            await configureCompetitionMapping(competitionId, code);
            return { ok: true as const, message: "Competition linked. You can now import a season." };
        }
        if (intent === "import") {
            const year = String(data.get("season") ?? "");
            if (!/^[1-9]\d{3}$/.test(year)) throw new Error("Enter a four-digit season start year.");
            const result = await importCalendar(competitionId, Number(year));
            return { ok: true as const, message: "Calendar import completed.", result, reportId: crypto.randomUUID() };
        }
        if (intent === "link") {
            const externalTeamId = String(data.get("externalTeamId") ?? "");
            if (!externalTeamId || externalTeamId.length > 1000) throw new Error("Invalid external team ID.");
            await linkImportedTeam(competitionId, externalTeamId, positiveId(data.get("teamId")));
            return { ok: true as const, message: "Team linked. Use Retry pending matches below to create its fixtures." };
        }
        throw new Error("Unknown import action.");
    } catch (error) {
        return { ok: false as const, message: error instanceof Error ? error.message : "Could not complete the operation." };
    }
}

type LoaderData = Awaited<ReturnType<typeof clientLoader>>;

function ImportWorkspace({ data, correctionFetcher }: { data: LoaderData; correctionFetcher: FetcherWithComponents<MappingCorrectionData> }) {
    const mappingFetcher = useFetcher<typeof clientAction>();
    const importFetcher = useFetcher<typeof clientAction>();
    const fetchers = useFetchers();
    const navigation = useNavigation();
    const busy = navigation.state !== "idle" || fetchers.some((fetcher) => fetcher.state !== "idle");
    const competition = data.competition!;
    const result = importFetcher.data && "result" in importFetcher.data ? importFetcher.data.result : undefined;
    return <div className="import-workspace">
        <div className="import-controls">
            <section aria-labelledby="import-mapping-title">
                <div className="import-section-heading"><span className="import-step">01</span><div><p className="import-eyebrow">Football-data.org</p><h2 id="import-mapping-title">Connect the competition</h2></div></div>
                <div className="import-competition">{competition.iconUrl && <img src={competition.iconUrl} alt="" width="48" height="48" />}<div><h3>{competition.name}</h3><p className="muted mb-0">{competition.country}</p></div></div>
                <Link className="text-link d-inline-block mb-3" to={`/competition/${competition.id}?view=all`}>View saved calendar →</Link>
                {data.mapping ? <><div className="import-mapping" role="status"><span className="import-tag">Connected</span><strong>{data.mapping.competitionCode}</strong><p className="muted small mb-0">This link is shared by all seasons.</p></div><MappingCorrection competitionId={competition.id} busy={busy} fetcher={correctionFetcher} /></> : <mappingFetcher.Form method="post">
                    <input type="hidden" name="intent" value="mapping" /><input type="hidden" name="competitionId" value={competition.id} />
                    <label className="form-label" htmlFor="import-code">Provider league code</label>
                    <input className="form-control" id="import-code" name="competitionCode" list="import-league-codes" placeholder="e.g. PD" pattern="[A-Za-z0-9]+" maxLength={100} required disabled={busy} aria-describedby="import-code-help" />
                    <datalist id="import-league-codes">{Object.entries(providerLeagues).map(([code, label]) => <option value={code} key={code}>{label}</option>)}</datalist>
                    <p className="muted small mt-2" id="import-code-help">Choose a suggestion or find the code in the <a href="https://docs.football-data.org/general/v4/lookup_tables.html#_league_codes" target="_blank" rel="noreferrer">official league-code table</a>. Access depends on your plan. A wrong connection can be removed after reviewing its cleanup.</p>
                    <button className="btn btn-outline-light" disabled={busy} type="submit">{mappingFetcher.state !== "idle" ? "Connecting…" : "Connect competition"}</button>
                </mappingFetcher.Form>}
                <ImportFeedback data={mappingFetcher.data} />
            </section>
            <section aria-labelledby="import-season-title">
                <div className="import-section-heading"><span className="import-step">02</span><div><p className="import-eyebrow">On demand</p><h2 id="import-season-title">Bring in the calendar</h2></div></div>
                {data.mapping && <p className="import-footnote mb-3">Importing <strong>{providerLeagues[data.mapping.competitionCode] ?? data.mapping.competitionCode}</strong> into <strong>{competition.name}</strong> ({data.mapping.competitionCode}). Check this connection before importing.</p>}
                <importFetcher.Form method="post">
                    <input type="hidden" name="intent" value="import" /><input type="hidden" name="competitionId" value={competition.id} />
                    <label className="form-label" htmlFor="import-season">Season start year</label>
                    <input className="form-control" id="import-season" name="season" type="number" min="1000" max="9999" step="1" required defaultValue={new Date().getFullYear()} disabled={busy || !data.mapping} aria-describedby="import-season-help" />
                    <p className="muted small mt-2" id="import-season-help">2026 means the 2026/27 season. Only pressing the button requests the provider’s calendar.</p>
                    <button className="btn btn-brand import-run" type="submit" disabled={busy || !data.mapping}>{importFetcher.state !== "idle" ? "Importing calendar…" : "Import calendar →"}</button>
                    {!data.mapping && <p className="muted small mt-2">Connect the competition to enable importing.</p>}
                    <ImportFeedback data={importFetcher.data} />
                </importFetcher.Form>
                <p className="import-footnote">New matches arrive without odds. Review and manage them in <Link to="/admin/matches">Match operations</Link>.</p>
            </section>
        </div>
        {result ? <ImportReport key={importFetcher.data && "reportId" in importFetcher.data ? importFetcher.data.reportId : undefined} result={result} teams={data.teams} busy={busy} onRetry={() => importFetcher.submit({ intent: "import", competitionId: competition.id, season: result.season }, { method: "post" })} /> : <section className="import-report import-awaiting" aria-labelledby="import-awaiting-title"><span className="import-watermark" aria-hidden="true">↙</span><p className="import-eyebrow">Your next matchday starts here</p><h2 id="import-awaiting-title">One season.<br />The whole calendar.</h2><p className="muted">Import matches, keep local team identities and review anything that needs your decision.</p><div className="import-awaiting-note"><span className="import-tag">Manual control</span><p className="muted mb-0">No scheduled sync. No provider request when you change the selected competition or season.</p></div></section>}
    </div>;
}

export default function CalendarImports({ loaderData }: { loaderData: LoaderData }) {
    const correctionFetcher = useFetcher<MappingCorrectionData>();
    const navigation = useNavigation();
    const fetchers = useFetchers();
    const busy = navigation.state !== "idle" || fetchers.some((fetcher) => fetcher.state !== "idle");
    return <main className="container-xl arena-page calendar-imports">
        <Link className="back-link" to="/admin">← Admin Panel</Link>
        <header className="import-hero"><div><p className="import-eyebrow">Matchday desk / Data operations</p><h1 className="page-title">Calendar imports<span aria-hidden="true">.</span></h1><p className="muted">Connect your league. Choose a season. Set the fixtures in motion.</p></div><span className="import-provider">FOOTBALL<br /><strong>DATA</strong></span></header>
        <Form method="get" className="import-selector">
            <label htmlFor="import-competition">Football competition</label><select className="form-select" id="import-competition" name="competitionId" defaultValue={loaderData.competition?.id ?? ""} key={loaderData.competition?.id ?? "none"} disabled={busy} required>
                <option value="" disabled>Select a competition…</option>{loaderData.competitions.map((competition) => <option key={competition.id} value={competition.id}>{competition.name} · {competition.country}</option>)}
            </select><button className="btn btn-outline-light" type="submit" disabled={busy || !loaderData.competitions.length}>{navigation.state !== "idle" ? "Opening…" : "Open competition →"}</button>
        </Form>
        {loaderData.competition && !loaderData.mapping && correctionFetcher.data?.resetCompetitionId === loaderData.competition.id && <ImportFeedback data={correctionFetcher.data} />}
        {!loaderData.competition && loaderData.competitions.length > 0 && <section className="import-saved" aria-labelledby="saved-competitions-title"><h2 id="saved-competitions-title">Browse saved competitions</h2><p className="muted">Open the local calendar without importing again or contacting the provider.</p><ul>{loaderData.competitions.map((competition) => <li key={competition.id}><span>{competition.name}<small className="muted">{competition.country}</small></span><Link className="text-link" to={`/competition/${competition.id}?view=all`}>View calendar →</Link></li>)}</ul></section>}
        {loaderData.competition ? <ImportWorkspace key={`${loaderData.competition.id}:${loaderData.mapping?.competitionCode ?? "unmapped"}`} data={loaderData} correctionFetcher={correctionFetcher} /> : <div className="import-empty"><h2>{loaderData.competitions.length ? "Choose your competition" : "No football competitions yet"}</h2><p className="muted">{loaderData.competitions.length ? "Select a local football competition above to configure its provider link and import a season." : "Create a competition under a sport with the football score rule in the Admin Panel first."}</p><Link className="text-link" to="/admin">Manage the catalogue →</Link></div>}
    </main>;
}
