import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { createMemoryRouter, RouterProvider, useLoaderData } from "react-router";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import CalendarImports, { clientAction, clientLoader } from "../../../app/routes/admin-imports";
import { requireAdmin } from "../../../app/services/auth-guards";
import { getCompetitionOptions } from "../../../app/services/competition-service";
import { getTeams } from "../../../app/services/team-service";
import { configureCompetitionMapping, getCompetitionMapping, getMappingResetPreview, importCalendar, linkImportedTeam, resetCompetitionMapping } from "../../../app/services/calendar-import-service";
import type { CalendarImportResultDTO } from "../../../app/dtos/CalendarImportDTO";
import { ApiError } from "../../../app/services/api-client";

vi.mock("../../../app/services/auth-guards", () => ({ requireAdmin: vi.fn() }));
vi.mock("../../../app/services/competition-service", () => ({ getCompetitionOptions: vi.fn() }));
vi.mock("../../../app/services/team-service", () => ({ getTeams: vi.fn() }));
vi.mock("../../../app/services/calendar-import-service", () => ({ configureCompetitionMapping: vi.fn(), getCompetitionMapping: vi.fn(), getMappingResetPreview: vi.fn(), importCalendar: vi.fn(), linkImportedTeam: vi.fn(), resetCompetitionMapping: vi.fn() }));

const football = { id: 1, name: "Football", iconUrl: null, scoreRule: "FOOTBALL" as const };
const league = { id: 3, name: "La Liga", country: "Spain", iconUrl: null, sport: football, defaultBestOfSets: null };
const secondLeague = { ...league, id: 4, name: "Premier League" };
const mapping = { competitionId: 3, provider: "FOOTBALL_DATA" as const, competitionCode: "PD" };
const resetPreview = { competitionId: 3, competitionName: "La Liga", provider: "FOOTBALL_DATA" as const,
    competitionCode: "PD", confirmationToken: "a".repeat(64), importedMatchIds: [101, 102], detachableTeams: { "7": "FC Barcelona" } };
const team = { id: 7, name: "FC Barcelona", country: "Spain", logoUrl: null, totalMatches: 0, wins: 0, draws: 0, losses: 0, goalsFor: 0, goalsAgainst: 0 };
const pendingTeam = { externalTeamId: "81", name: "Barcelona", candidateTeamIds: [7] };
const report: CalendarImportResultDTO = { competitionId: 3, season: 2026, created: 2, updated: 1, unchanged: 4, pending: [
    { externalMatchId: 101, reason: "TEAM_REVIEW_REQUIRED", teams: [pendingTeam] },
    { externalMatchId: 102, reason: "TEAM_REVIEW_REQUIRED", teams: [pendingTeam] },
] };
const routers: ReturnType<typeof createMemoryRouter>[] = [];

beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(getCompetitionOptions).mockResolvedValue([league, secondLeague]);
    vi.mocked(getCompetitionMapping).mockResolvedValue(mapping);
    vi.mocked(getTeams).mockResolvedValue([team, { ...team, id: 8, name: "Other team" }]);
    vi.mocked(importCalendar).mockResolvedValue(report);
    vi.mocked(getMappingResetPreview).mockResolvedValue(resetPreview);
});
afterEach(() => routers.splice(0).forEach((router) => router.dispose()));

function request(data: Record<string, string>) {
    const body = new FormData();
    Object.entries(data).forEach(([key, value]) => body.set(key, value));
    return { request: new Request("http://localhost/admin/imports", { method: "POST", body }) } as never;
}

function renderPage(url = "/admin/imports?competitionId=3") {
    function Component() {
        return <CalendarImports loaderData={useLoaderData() as Awaited<ReturnType<typeof clientLoader>>} />;
    }
    const router = createMemoryRouter([{ path: "/admin/imports", loader: clientLoader, action: clientAction, Component }], { initialEntries: [url] });
    routers.push(router);
    render(<RouterProvider router={router} />);
    return router;
}

it("guards direct reads and mutations before touching the API", async () => {
    const denied = new Response(null, { status: 403 });
    vi.mocked(requireAdmin).mockRejectedValue(denied);
    await expect(clientLoader({ request: new Request("http://localhost/admin/imports") } as never)).rejects.toBe(denied);
    await expect(clientAction(request({ competitionId: "3", intent: "import", season: "2026" }))).rejects.toBe(denied);
    expect(getCompetitionOptions).not.toHaveBeenCalled();
    expect(importCalendar).not.toHaveBeenCalled();
});

it("only offers football competitions and does not request the provider on selection", async () => {
    vi.mocked(getCompetitionOptions).mockResolvedValue([league, { ...secondLeague, sport: { ...football, scoreRule: "TENNIS" } }]);
    renderPage();
    expect(await screen.findByLabelText("Football competition")).toHaveValue("3");
    expect(screen.queryByRole("option", { name: /Premier League/ })).not.toBeInTheDocument();
    expect(importCalendar).not.toHaveBeenCalled();
    fireEvent.change(screen.getByLabelText("Season start year"), { target: { value: "2025" } });
    expect(importCalendar).not.toHaveBeenCalled();
});

it("handles an empty catalogue without enabling imports", async () => {
    vi.mocked(getCompetitionOptions).mockResolvedValue([]);
    renderPage("/admin/imports");
    expect(await screen.findByText("No football competitions yet")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /Open competition/ })).toBeDisabled();
    expect(getCompetitionMapping).not.toHaveBeenCalled();
});

it("rejects a selected competition outside the available football catalogue", async () => {
    await expect(clientLoader({ request: new Request("http://localhost/admin/imports?competitionId=999") } as never)).rejects.toMatchObject({ status: 404 });
    expect(getCompetitionMapping).not.toHaveBeenCalled();
});

it("connects an unconfigured competition before enabling the import", async () => {
    vi.mocked(getCompetitionMapping).mockResolvedValue(null);
    vi.mocked(configureCompetitionMapping).mockImplementation(async () => {
        vi.mocked(getCompetitionMapping).mockResolvedValue(mapping);
        return mapping;
    });
    renderPage();
    fireEvent.change(await screen.findByLabelText("Provider league code"), { target: { value: "pd" } });
    expect(screen.getByRole("button", { name: /Import calendar/ })).toBeDisabled();
    fireEvent.click(screen.getByRole("button", { name: "Connect competition" }));
    expect(await screen.findByText("Connected")).toBeInTheDocument();
    await waitFor(() => expect(screen.getByRole("button", { name: /Import calendar/ })).toBeEnabled());
    expect(configureCompetitionMapping).toHaveBeenCalledWith(3, "PD");
    expect(importCalendar).not.toHaveBeenCalled();
});

it("imports the chosen season, groups repeated teams and requires an explicit candidate choice", async () => {
    renderPage();
    fireEvent.change(await screen.findByLabelText("Season start year"), { target: { value: "2026" } });
    fireEvent.click(screen.getByRole("button", { name: /Import calendar/ }));
    expect(await screen.findByRole("heading", { name: "Import report" })).toBeInTheDocument();
    expect(importCalendar).toHaveBeenCalledExactlyOnceWith(3, 2026);
    expect(screen.getAllByLabelText("Link Barcelona to an existing team")).toHaveLength(1);
    const choice = screen.getByLabelText("Link Barcelona to an existing team");
    expect(choice).toHaveValue("");
    expect(within(choice).getByRole("group", { name: "Suggested matches" })).toHaveTextContent("FC Barcelona");
    expect(within(choice).getByRole("group", { name: "Other existing teams" })).toHaveTextContent("Other team");
    fireEvent.change(choice, { target: { value: "7" } });
    fireEvent.click(screen.getByRole("button", { name: "Confirm link" }));
    expect(await screen.findByText(/Team linked. Use Retry pending matches/)).toBeInTheDocument();
    expect(linkImportedTeam).toHaveBeenCalledWith(3, "81", 7);
    expect(importCalendar).toHaveBeenCalledTimes(1);
    expect(screen.getByText("Pending matches (2)")).toBeInTheDocument();
    vi.mocked(importCalendar).mockResolvedValue({ ...report, pending: [], created: 2, unchanged: 6 });
    fireEvent.click(screen.getByRole("button", { name: "Retry pending matches" }));
    expect(await screen.findByText("Calendar up to date")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: /View competition/ })).toHaveAttribute("href", "/competition/3");
});

it("offers saved calendars before an import and does not contact the provider to browse them", async () => {
    renderPage("/admin/imports");
    expect(await screen.findByRole("heading", { name: "Browse saved competitions" })).toBeInTheDocument();
    expect(screen.getAllByRole("link", { name: /View calendar/ }).map((link) => link.getAttribute("href")))
        .toEqual(["/competition/3?view=all", "/competition/4?view=all"]);
    expect(importCalendar).not.toHaveBeenCalled();
});

it("previews cleanup without changing data and keeps team removal opt-in", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Correct connection" }));
    expect(await screen.findByText(/2 imported matches will be permanently deleted/)).toBeInTheDocument();
    expect(screen.getByLabelText("FC Barcelona · #7")).not.toBeChecked();
    expect(resetCompetitionMapping).not.toHaveBeenCalled();
    expect(importCalendar).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(screen.queryByRole("heading", { name: "Review connection cleanup" })).not.toBeInTheDocument();
    expect(resetCompetitionMapping).not.toHaveBeenCalled();
});

it("cleans a confirmed connection, removes the stale report and allows configuring the correct code", async () => {
    vi.mocked(resetCompetitionMapping).mockImplementation(async () => { vi.mocked(getCompetitionMapping).mockResolvedValue(null); });
    vi.mocked(configureCompetitionMapping).mockImplementation(async (_, code) => {
        const nextMapping = { ...mapping, competitionCode: code };
        vi.mocked(getCompetitionMapping).mockResolvedValue(nextMapping);
        return nextMapping;
    });
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: /Import calendar/ }));
    await screen.findByRole("heading", { name: "Import report" });
    fireEvent.click(screen.getByRole("button", { name: "Correct connection" }));
    fireEvent.change(await screen.findByLabelText("Type PD to confirm"), { target: { value: "PD" } });
    fireEvent.click(screen.getByLabelText("FC Barcelona · #7"));
    fireEvent.click(screen.getByRole("button", { name: "Clean up and disconnect" }));
    expect(await screen.findByText(/Connection removed/)).toBeInTheDocument();
    expect(resetCompetitionMapping).toHaveBeenCalledWith(3, "a".repeat(64), "PD", [7]);
    expect(screen.queryByRole("heading", { name: "Import report" })).not.toBeInTheDocument();
    const code = await screen.findByLabelText("Provider league code");
    fireEvent.change(code, { target: { value: "BL1" } });
    fireEvent.click(screen.getByRole("button", { name: "Connect competition" }));
    expect(await screen.findByText("BL1", { selector: "strong" })).toBeInTheDocument();
    expect(screen.queryByText(/Connection removed/)).not.toBeInTheDocument();
    expect(screen.queryByRole("heading", { name: "Import report" })).not.toBeInTheDocument();
    expect(importCalendar).toHaveBeenCalledTimes(1);
});

it("requires a fresh preview after a concurrent modification", async () => {
    vi.mocked(resetCompetitionMapping).mockRejectedValue(new ApiError("The competition changed. Review again.", 409));
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Correct connection" }));
    fireEvent.change(await screen.findByLabelText("Type PD to confirm"), { target: { value: "PD" } });
    fireEvent.click(screen.getByRole("button", { name: "Clean up and disconnect" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("competition changed");
    expect(screen.queryByRole("button", { name: "Clean up and disconnect" })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Refresh cleanup preview" }));
    expect(await screen.findByLabelText("Type PD to confirm")).toHaveValue("");
    expect(getMappingResetPreview).toHaveBeenCalledTimes(2);
});

it("disconnects an unused mapping without requesting an import or selecting teams", async () => {
    vi.mocked(getMappingResetPreview).mockResolvedValue({ ...resetPreview, importedMatchIds: [], detachableTeams: {} });
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Correct connection" }));
    expect(await screen.findByText(/No imported matches will be deleted/)).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText("Type PD to confirm"), { target: { value: "PD" } });
    fireEvent.click(screen.getByRole("button", { name: "Clean up and disconnect" }));
    await waitFor(() => expect(resetCompetitionMapping).toHaveBeenCalledWith(3, "a".repeat(64), "PD", []));
    expect(importCalendar).not.toHaveBeenCalled();
});

it("rejects cleanup without a valid preview token and typed code", async () => {
    expect((await clientAction(request({ intent: "reset", competitionId: "3", confirmedCode: "PD" }))).ok).toBe(false);
    expect(resetCompetitionMapping).not.toHaveBeenCalled();
});

it("always links to the saved competition and retries the report's season even if the draft year changes", async () => {
    renderPage();
    expect(await screen.findByRole("link", { name: "View saved calendar →" })).toHaveAttribute("href", "/competition/3?view=all");
    fireEvent.change(screen.getByLabelText("Season start year"), { target: { value: "2026" } });
    fireEvent.click(screen.getByRole("button", { name: /Import calendar/ }));
    await screen.findByRole("heading", { name: "Import report" });
    fireEvent.change(screen.getByLabelText("Season start year"), { target: { value: "2025" } });
    fireEvent.click(screen.getByRole("button", { name: "Retry pending matches" }));
    await waitFor(() => expect(importCalendar).toHaveBeenCalledTimes(2));
    expect(importCalendar).toHaveBeenLastCalledWith(3, 2026);
});

it("disables controls during an import and displays a retryable provider failure", async () => {
    let reject!: (error: Error) => void;
    vi.mocked(importCalendar).mockReturnValue(new Promise((_, failure) => { reject = failure; }));
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: /Import calendar/ }));
    expect(await screen.findByRole("button", { name: "Importing calendar…" })).toBeDisabled();
    expect(screen.getByLabelText("Football competition")).toBeDisabled();
    reject(new ApiError("Provider rate limit reached. Try again later.", 503));
    expect(await screen.findByRole("alert")).toHaveTextContent("rate limit");
    await waitFor(() => expect(screen.getByRole("button", { name: /Import calendar/ })).toBeEnabled());
});

it("keeps the other team actionable after confirming one side of the same pending fixture", async () => {
    vi.mocked(importCalendar).mockResolvedValue({ ...report, pending: [
        { externalMatchId: 101, reason: "TEAM_REVIEW_REQUIRED", teams: [pendingTeam, { externalTeamId: "86", name: "Madrid", candidateTeamIds: [8] }] },
        { externalMatchId: 102, reason: "TEAM_REVIEW_REQUIRED", teams: [pendingTeam] },
    ] });
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: /Import calendar/ }));
    fireEvent.change(await screen.findByLabelText("Link Barcelona to an existing team"), { target: { value: "7" } });
    fireEvent.click(within(screen.getByRole("heading", { name: "Barcelona" }).closest("article")!).getByRole("button", { name: "Confirm link" }));
    expect(await screen.findByText(/1 team link confirmed/)).toBeInTheDocument();
    expect(screen.getByText("Link needed: Madrid")).toBeInTheDocument();
    expect(screen.getByText("Team links confirmed — ready to retry")).toBeInTheDocument();
    const madrid = screen.getByLabelText("Link Madrid to an existing team");
    await waitFor(() => expect(madrid).toBeEnabled());
    fireEvent.change(madrid, { target: { value: "8" } });
    fireEvent.click(screen.getByRole("button", { name: "Confirm link" }));
    expect(await screen.findByText(/2 team links confirmed/)).toBeInTheDocument();
    expect(importCalendar).toHaveBeenCalledTimes(1);
    vi.mocked(importCalendar).mockResolvedValue({ ...report, pending: [], created: 2 });
    fireEvent.click(screen.getByRole("button", { name: "Retry pending matches" }));
    expect(await screen.findByText("Calendar up to date")).toBeInTheDocument();
});

it("shows failed team links without discarding the report or triggering another import", async () => {
    vi.mocked(linkImportedTeam).mockRejectedValue(new ApiError("Team already linked to another external ID.", 409));
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: /Import calendar/ }));
    fireEvent.change(await screen.findByLabelText("Link Barcelona to an existing team"), { target: { value: "8" } });
    fireEvent.click(screen.getByRole("button", { name: "Confirm link" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("already linked");
    expect(screen.getByRole("heading", { name: "Import report" })).toBeInTheDocument();
    expect(importCalendar).toHaveBeenCalledTimes(1);
});

it("clears the previous competition's report when opening another competition", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: /Import calendar/ }));
    await screen.findByRole("heading", { name: "Import report" });
    fireEvent.change(screen.getByLabelText("Football competition"), { target: { value: "4" } });
    fireEvent.click(screen.getByRole("button", { name: /Open competition/ }));
    await waitFor(() => expect(screen.queryByRole("heading", { name: "Import report" })).not.toBeInTheDocument());
    expect(await screen.findByRole("heading", { name: "Premier League" })).toBeInTheDocument();
    expect(importCalendar).toHaveBeenCalledTimes(1);
});

it.each(["", "2026.5", "26", "-2026", "10000"])("rejects invalid seasons (%s) before requesting the provider", async (season) => {
    expect((await clientAction(request({ intent: "import", competitionId: "3", season }))).ok).toBe(false);
    expect(importCalendar).not.toHaveBeenCalled();
});

it.each([
    { intent: "mapping", competitionId: "0", competitionCode: "PD" },
    { intent: "mapping", competitionId: "3", competitionCode: "P/D" },
    { intent: "link", competitionId: "3", externalTeamId: "81", teamId: "" },
    { intent: "link", competitionId: "3", externalTeamId: "", teamId: "7" },
    { intent: "other", competitionId: "3" },
])("rejects invalid actions before any write: %j", async (payload) => {
    expect((await clientAction(request(payload))).ok).toBe(false);
    expect(configureCompetitionMapping).not.toHaveBeenCalled();
    expect(linkImportedTeam).not.toHaveBeenCalled();
});
