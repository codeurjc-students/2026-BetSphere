import { useEffect, useState } from "react";
import { Link, useFetcher } from "react-router";
import type { Route } from "./+types/admin";
import { requireAdmin } from "../services/auth-guards";
import { getSportOptions, getSportsPage } from "../services/sport-service";
import { getCompetitionOptions, getCompetitionsPage } from "../services/competition-service";
import { getMatches, getMatchesPage } from "../services/match-service";
import { getTeams, getTeamsPage } from "../services/team-service";
import type { SportDTO } from "../dtos/SportDTO";
import type { CompetitionDTO } from "../dtos/CompetitionDTO";
import type { TeamDTO } from "../dtos/TeamDTO";
import type { MatchDTO } from "../dtos/MatchDTO";
import type { UserDTO } from "../dtos/UserDTO";
import { getUsersPage } from "../services/user-service";
import { formatDateTime } from "../services/format-date";
import LoadMore from "../components/LoadMore";
import type { PageDTO } from "../dtos/PageDTO";
import { performAdminAction, type AdminEntity } from "../services/admin-actions";
import { statusLabels } from "../services/match-lifecycle";

const PAGE_SIZE = 10;

const pageLoaders = { users: getUsersPage, sports: getSportsPage, competitions: getCompetitionsPage, teams: getTeamsPage, matches: getMatchesPage };

export async function clientLoader(args: Route.ClientLoaderArgs) {
  await requireAdmin(args);
  const url = new URL(args.request.url);
  const entity = url.searchParams.get("entity") as Entity | null;
  if (!entity || !(entity in pageLoaders)) {
    const [users, sports, competitions, teams, matches, sportOptions, competitionOptions, teamOptions, matchDependencies] = await Promise.all([
      getUsersPage(), getSportsPage(), getCompetitionsPage(), getTeamsPage(), getMatchesPage(),
      getSportOptions(), getCompetitionOptions(), getTeams(), getMatches(),
    ]);
    return {
      kind: "initial" as const,
      pages: { users, sports, competitions, teams, matches },
      options: { sports: sportOptions, competitions: competitionOptions, teams: teamOptions, matchDependencies },
    };
  }
  const page = Math.max(0, Number(url.searchParams.get("page") ?? 0));
  return { kind: "page" as const, entity, page: await pageLoaders[entity](page, PAGE_SIZE) };
}

export async function clientAction({ request }: Route.ClientActionArgs) {
  await requireAdmin({ request });
  return performAdminAction(request);
}

type Entity = AdminEntity;
type Item = UserDTO | SportDTO | CompetitionDTO | TeamDTO | MatchDTO;
type AdditionalPages = Partial<Record<Entity, PageDTO<Item>[]>>;
type AdminResponse =
  | { ok: true; intent: string; entity: Entity; warning?: string }
  | { ok: false; intent: string; entity?: Entity; error: string }
  | { kind: "page"; entity: Entity; page: PageDTO<Item> };
type Field = { name: string; label: string; type?: string; options?: { value: string; label: string }[] };
const entityNames: Record<Entity, string> = { users: "Users", sports: "Sports", competitions: "Competitions", teams: "Teams", matches: "Matches" };

const fieldMap: Record<Entity, Field[]> = {
  users: [],
  sports: [{ name: "name", label: "Name" }, { name: "scoreRule", label: "Score format", type: "select", options: [{ value: "FOOTBALL", label: "Football · goals" }, { value: "BASKETBALL", label: "Basketball · points" }, { value: "TENNIS", label: "Tennis · sets" }] }, { name: "image", label: "Image", type: "file" }],
  competitions: [{ name: "name", label: "Name" }, { name: "country", label: "Country" }, { name: "sportId", label: "Sport", type: "select" }, { name: "defaultBestOfSets", label: "Default tennis format (tennis only)", type: "select", options: [{ value: "3", label: "Best of 3 sets" }, { value: "5", label: "Best of 5 sets" }] }, { name: "image", label: "Image", type: "file" }],
  teams: [{ name: "name", label: "Name" }, { name: "country", label: "Country" }, { name: "image", label: "Image", type: "file" }, { name: "competitionId", label: "Competition", type: "select" }],
  matches: [
    { name: "homeTeamId", label: "Home team", type: "select" }, { name: "awayTeamId", label: "Away team", type: "select" },
    { name: "competitionId", label: "Competition", type: "select" }, { name: "matchDate", label: "Date and time", type: "datetime-local" },
    { name: "season", label: "Season starting year (optional)", type: "number" },
    { name: "homeOdds", label: "Home odds", type: "number" }, { name: "drawOdds", label: "Draw odds", type: "number" },
    { name: "awayOdds", label: "Away odds", type: "number" },
    { name: "bestOfSets", label: "Tennis format override (optional)", type: "select", options: [{ value: "3", label: "Best of 3 sets" }, { value: "5", label: "Best of 5 sets" }] },
    { name: "gameStatus", label: "Status", type: "select", options: Object.entries(statusLabels).filter(([value]) => value !== "LIVE").map(([value, label]) => ({ value, label })) },
  ],
};

export default function AdminPage({ loaderData }: Route.ComponentProps) {
  const [active, setActive] = useState<Entity>("sports");
  const [formError, setFormError] = useState("");
  const [deleteError, setDeleteError] = useState("");
  const [notice, setNotice] = useState<{ message: string; warning?: boolean } | null>(null);
  const [editing, setEditing] = useState<Item | null>(null);
  const [form, setForm] = useState<Record<string, string>>({});
  const [formOpen, setFormOpen] = useState(false);
  const [pendingDelete, setPendingDelete] = useState<Item | null>(null);

  useEffect(() => {
    if (!pendingDelete) return;
    function dismissOnEscape(event: KeyboardEvent) {
      if (event.key === "Escape") {
        setPendingDelete(null);
        setDeleteError("");
      }
    }
    document.addEventListener("keydown", dismissOnEscape);
    return () => document.removeEventListener("keydown", dismissOnEscape);
  }, [pendingDelete]);
  const fetcher = useFetcher<AdminResponse>();
  const [lastResponse, setLastResponse] = useState(fetcher.data);
  const [pagination, setPagination] = useState({ loaderData, pages: {} as AdditionalPages });
  const additionalPages = pagination.loaderData === loaderData ? pagination.pages : {};
  const initial = loaderData.kind === "initial" ? loaderData : undefined;
  const { sports: sportOptions = [], competitions: competitionOptions = [], teams: teamOptions = [], matchDependencies = [] } = initial?.options ?? {};
  const latestPage = (entity: Entity) => additionalPages[entity]?.at(-1) ?? initial?.pages[entity];
  const activePage = latestPage(active);

  const result = fetcher.data;
  if (result !== lastResponse) {
    setLastResponse(result);
    if (result && "page" in result) {
      const { entity, page } = result;
      const previous = latestPage(entity);
      if (previous && page.number === previous.number + 1) {
        setPagination({ loaderData, pages: { ...additionalPages, [entity]: [...(additionalPages[entity] ?? []), page] } });
      }
    } else if (result && (!result.entity || result.entity === active)) {
      if (result.ok) {
        setFormError(""); setDeleteError(""); setPendingDelete(null); setFormOpen(false); setEditing(null);
        const actionWord = result.intent === "delete" ? "deleted" : result.intent === "edit" ? "updated" : "created";
        const message = `${entityNames[result.entity]} successfully ${actionWord}.`;
        setNotice({ message: result.warning ? `${message} ${result.warning}` : message, warning: Boolean(result.warning) });
      } else if (result.intent === "delete") {
        setDeleteError(result.error);
      } else {
        setFormError(result.error);
      }
    }
  }

  useEffect(() => {
    if (!notice && !formError && !deleteError) return;
    const timeout = window.setTimeout(() => { setNotice(null); setFormError(""); setDeleteError(""); }, 5000);
    return () => window.clearTimeout(timeout);
  }, [notice, formError, deleteError]);

  const [recordQuery, setRecordQuery] = useState("");
  const rows: Item[] = [...(initial?.pages[active].content ?? []), ...(additionalPages[active] ?? []).flatMap((page) => page.content)];
  const fields = active === "users" ? [] : active === "teams" && editing
    ? fieldMap.teams.filter((field) => field.name !== "competitionId")
    : fieldMap[active];
  const optionsFor = (field: string) => field === "sportId" ? sportOptions.map((row) => ({ value: String(row.id), label: row.name }))
    : field === "competitionId" ? competitionOptions.map((row) => ({ value: String(row.id), label: row.name }))
    : field === "homeTeamId" || field === "awayTeamId" ? teamOptions.map((row) => ({ value: String(row.id), label: row.name })) : [];

  function startCreate() {
    setEditing(null);
    setFormOpen(true);
    setFormError("");
    const defaults: Record<string, string> = {};
    if (active === "matches") defaults.gameStatus = "SCHEDULED";
    setForm(defaults); setNotice(null);
  }

  function startEdit(item: Item) {
    setEditing(item); setFormError(""); setNotice(null);
    setFormOpen(true);
    const source = item as unknown as Record<string, unknown>;
    const values: Record<string, string> = {};
    for (const field of fields) {
      if (field.name === "sportId") values.sportId = String((item as CompetitionDTO).sport.id);
      else if (field.name === "homeTeamId" || field.name === "awayTeamId" || field.name === "competitionId") values[field.name] = String(source[field.name] ?? "");
      else if (field.name === "matchDate") values.matchDate = String(source.matchDate ?? "").slice(0, 16);
      else if (field.name === "gameStatus" && source.gameStatus === "LIVE") values.gameStatus = "PLAYING";
      else values[field.name] = source[field.name] == null ? "" : String(source[field.name]);
    }
    setForm(values);
  }

  function deleteBlockReason(item: Item | null) {
    if (!item || active === "users") return "";
    const id = (item as { id: number }).id;
    if (active === "sports") {
      const count = competitionOptions.filter((competition) => competition.sport.id === id).length;
      return count ? `This sport has ${count} associated ${count === 1 ? "competition" : "competitions"}. Delete those competitions first.` : "";
    }
    if (active === "competitions") {
      const count = matchDependencies.filter((match) => match.competitionId === id).length;
      return count ? `This competition has ${count} associated ${count === 1 ? "match" : "matches"}. Delete those matches first.` : "";
    }
    if (active === "teams") {
      const count = matchDependencies.filter((match) => match.homeTeamId === id || match.awayTeamId === id).length;
      return count ? `This team participates in ${count} ${count === 1 ? "match" : "matches"}. Delete those matches first.` : "";
    }
    return "";
  }

  function describe(item: Item) {
    if (active === "users") { const row = item as UserDTO; return [row.username, row.email]; }
    if (active === "sports") { const row = item as SportDTO; return [row.name, `${row.competitions?.length ?? 0} competitions`]; }
    if (active === "competitions") { const row = item as CompetitionDTO; return [row.name, `${row.country} · ${row.sport.name}`]; }
    if (active === "teams") { const row = item as TeamDTO; return [row.name, row.country]; }
    const row = item as MatchDTO; return [`${row.homeTeam} vs ${row.awayTeam}`, `${formatDateTime(row.matchDate)} · ${row.gameStatus}`];
  }

  const search = recordQuery.trim().toLowerCase();
  const visibleRows = rows.filter((item) => describe(item).join(" ").toLowerCase().includes(search));

  return <main className="container-xl arena-page admin-workspace">
    <header className="arena-hero admin-hero"><h1 className="page-title">Admin Panel</h1><p className="muted">Choose the task you want to perform.</p></header>
    <nav className="admin-task-links" aria-label="Administration tasks">
      <Link className="surface-card" to="/admin/matches"><strong>Scores &amp; synchronization →</strong><span>Find a match, update its score or status, synchronize with the provider, pause or resume updates.</span></Link>
      <Link className="surface-card" to="/admin/imports"><strong>Calendar imports →</strong><span>Import a competition season, connect teams and resolve pending fixtures.</span></Link>
      <Link className="surface-card" to="/admin/statistics"><strong>Statistics backfill →</strong><span>Process saved results by competition and season without importing the calendar.</span></Link>
    </nav>
    <h2 className="section-title mt-4">Catalog &amp; users</h2>
    <p className="muted">Create and edit catalog records below. For live scores and provider updates, open Scores &amp; synchronization.</p>

    <div className="admin-tabs d-flex flex-wrap gap-2 mt-4" role="tablist" aria-label="Entities">
      {(Object.keys(entityNames) as Entity[]).map((entity) => <button key={entity} type="button" role="tab" aria-selected={active === entity} className={`btn ${active === entity ? "btn-brand" : "btn-outline-light"}`} onClick={() => { setActive(entity); setRecordQuery(""); setEditing(null); setForm({}); setFormOpen(false); setPendingDelete(null); setFormError(""); setDeleteError(""); setNotice(null); }}>{entityNames[entity]} <span className="admin-count">{latestPage(entity)?.totalElements ?? 0}</span></button>)}
    </div>

    {notice && <div className={`alert ${notice.warning ? "alert-warning" : "alert-success"} mt-3`} role="status">{notice.message}</div>}

    <section className="surface-card mt-3">
      <div className="d-flex flex-wrap justify-content-between align-items-center gap-3">
        <div><h2 className="h5 fw-bold mb-1">{entityNames[active]}</h2><p className="muted small mb-0">{visibleRows.length} shown · {rows.length} loaded · {activePage?.totalElements ?? 0} total</p></div>
        {active !== "users" && <button className="btn btn-brand" type="button" onClick={startCreate}>New record</button>}
      </div>
      <label className="search-field admin-search">
        <span aria-hidden="true">⌕</span>
        <span className="visually-hidden">Search loaded records</span>
        <input type="search" placeholder="Search loaded records" value={recordQuery}
          onChange={(event) => setRecordQuery(event.target.value)} />
      </label>
      {visibleRows.length === 0 ? <p className="muted mt-4 mb-0">{search ? "No loaded records match this search." : "No records found yet."}</p> : <><div className="table-responsive mt-3"><table className="table align-middle"><thead><tr><th>ID</th><th>{active === "users" ? "User" : "Name / match"}</th><th>{active === "users" ? "Email" : "Details"}</th>{active === "users" && <th>Role</th>}{active !== "users" && <th className="text-end">Actions</th>}</tr></thead><tbody>{visibleRows.map((item) => { const [name, details] = describe(item); const userRow = active === "users" ? item as UserDTO : null; return <tr key={(item as { id: number }).id}><td>{(item as { id: number }).id}</td><td className="fw-semibold">{active === "competitions" ? <Link className="text-link" to={`/competition/${(item as CompetitionDTO).id}?view=all`}>{name}</Link> : active === "teams" ? <Link className="text-link" to={`/team/${(item as TeamDTO).id}`}>{name}</Link> : name}</td><td className="muted">{details}</td>{userRow ? <td><span className="admin-role">{userRow.roles.join(", ") || "No role"}</span></td> : <td className="text-end text-nowrap">{active === "matches" && <Link className="btn btn-sm btn-outline-light me-2" to={`/admin/matches/${(item as MatchDTO).id}`}>Manage</Link>}<button type="button" className="btn btn-sm btn-outline-light me-2" onClick={() => startEdit(item)}>Edit</button><button type="button" className="btn btn-sm btn-outline-danger" onClick={() => setPendingDelete(item)}>Delete</button></td>}</tr>; })}</tbody></table></div></>}
      {activePage && !activePage.last && <LoadMore loading={fetcher.state !== "idle"} onClick={() => fetcher.load(`/admin?entity=${active}&page=${activePage.number + 1}&size=${PAGE_SIZE}`)} />}
    </section>

    {formOpen && <section key={`${active}-${(editing as { id: number } | null)?.id ?? "new"}`} className="surface-card mt-3" aria-label={`${entityNames[active]} form`}>
      <div className="d-flex justify-content-between align-items-center mb-3"><h2 className="h5 fw-bold mb-0">{editing ? "Edit" : "Create"} {entityNames[active]}</h2><button type="button" className="btn-close btn-close-white" aria-label="Close form" onClick={() => { setForm({}); setEditing(null); setFormOpen(false); setFormError(""); }} /></div>
      {formError && <div className="alert alert-danger mb-3" role="alert">{formError}</div>}
      <fetcher.Form method="post" encType="multipart/form-data"><input type="hidden" name="entity" value={active} /><input type="hidden" name="intent" value={editing ? "edit" : "create"} />{editing && <input type="hidden" name="id" value={(editing as { id: number }).id} />}<div className="row g-3">{fields.map((field) => {
        const options = field.options ?? optionsFor(field.name);
        const required = !["image", "homeOdds", "drawOdds", "awayOdds", "scoreRule", "defaultBestOfSets", "bestOfSets", "season"].includes(field.name);
        return <div className="col-md-6" key={field.name}><label className="form-label" htmlFor={`admin-${field.name}`}>{field.label}</label>{field.type === "select" ? <select id={`admin-${field.name}`} name={field.name} className="form-select" required={required} defaultValue={form[field.name] ?? ""}><option value="">Select…</option>{options.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}</select> : field.type === "file" ? <input id={`admin-${field.name}`} name="image" className="form-control" type="file" accept="image/jpeg,image/png,image/webp,image/gif" /> : <input id={`admin-${field.name}`} name={field.name} className="form-control" type={field.type ?? "text"} required={required} step={field.type === "number" ? "any" : undefined} defaultValue={form[field.name] ?? ""} />}</div>;
      })}</div><div className="d-flex justify-content-end gap-2 mt-4"><button type="button" className="btn btn-outline-light" onClick={() => { setForm({}); setEditing(null); setFormOpen(false); setFormError(""); }}>Cancel</button><button type="submit" className="btn btn-brand" disabled={fetcher.state !== "idle"}>{fetcher.state !== "idle" ? "Saving…" : "Save"}</button></div></fetcher.Form>
    </section>}
    {pendingDelete && <div className="admin-modal-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) { setPendingDelete(null); setDeleteError(""); } }}>
      <section className="admin-modal surface-card" role="dialog" aria-modal="true" aria-labelledby="admin-delete-title" aria-describedby="admin-delete-description">
        <div className="admin-modal-icon" aria-hidden="true">!</div>
        <div className="eyebrow">Confirm action</div>
        <h2 className="h4 fw-bold mt-2" id="admin-delete-title">Delete this record?</h2>
        <p className="muted mt-2 mb-0" id="admin-delete-description">{deleteBlockReason(pendingDelete) || (active === "teams" ? "The team will be unlinked from its competitions and deleted if it does not participate in matches. This action cannot be undone." : `It will be permanently deleted from ${entityNames[active].toLowerCase()}. This action cannot be undone.`)}</p>
        {deleteError && <div className="alert alert-danger mt-3 mb-0" role="alert">{deleteError}</div>}
        <div className="d-flex justify-content-end gap-2 mt-4"><button type="button" autoFocus className="btn btn-outline-light" onClick={() => { setPendingDelete(null); setDeleteError(""); }}>Cancel</button><fetcher.Form method="post"><input type="hidden" name="entity" value={active} /><input type="hidden" name="intent" value="delete" /><input type="hidden" name="id" value={(pendingDelete as { id: number }).id} /><button type="submit" className="btn btn-danger" disabled={Boolean(deleteBlockReason(pendingDelete)) || fetcher.state !== "idle"}>{fetcher.state !== "idle" ? "Deleting…" : "Delete"}</button></fetcher.Form></div>
      </section>
    </div>}
  </main>;
}
