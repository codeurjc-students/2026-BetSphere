import { setMatchSyncPaused, synchronizeMatch } from "../../../app/services/match-sync-service";
import { fireEvent, render, screen, within, waitFor } from "@testing-library/react";
import { createMemoryRouter, RouterProvider, useLoaderData } from "react-router";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import MatchOperationsDetail, { clientAction, clientLoader } from "../../../app/routes/admin-match";
import MatchOperationsPage, { clientLoader as listLoader } from "../../../app/routes/admin-matches";
import { requireAdmin } from "../../../app/services/auth-guards";
import { getMatchById, getMatchesPage, updateMatchScore, updateMatchStatus } from "../../../app/services/match-service";
import type { MatchViewDTO } from "../../../app/dtos/MatchViewDTO";

vi.mock("../../../app/services/match-sync-service", () => ({ setMatchSyncPaused: vi.fn(), synchronizeMatch: vi.fn() }));
vi.mock("../../../app/services/auth-guards", () => ({ requireAdmin: vi.fn() }));
vi.mock("../../../app/services/match-service", () => ({ getMatchById: vi.fn(), getMatchesPage: vi.fn(), updateMatchScore: vi.fn(), updateMatchStatus: vi.fn() }));

function match(overrides: Partial<MatchViewDTO> = {}): MatchViewDTO {
    const team = (id: number, name: string) => ({ id, name, country: "Spain", logoUrl: null, totalMatches: 0, wins: 0, draws: 0, losses: 0, goalsFor: 0, goalsAgainst: 0 });
    return { id: 12, homeTeam: team(1, "Home"), awayTeam: team(2, "Away"), matchDate: "2030-06-01T18:00:00", homeOdds: null, drawOdds: null, awayOdds: null,
        gameStatus: "SCHEDULED", score: null, scoreRule: "FOOTBALL", bestOfSets: null, finishedAt: null, lastModifiedBy: null, lastModifiedAt: null,
        competition: { id: 3, name: "League", country: "Spain", iconUrl: null, defaultBestOfSets: null, sport: { id: 1, name: "Football", iconUrl: null, scoreRule: "FOOTBALL" } }, ...overrides };
}
const routers: ReturnType<typeof createMemoryRouter>[] = [];
beforeEach(() => {
    vi.resetAllMocks();
});
afterEach(() => routers.splice(0).forEach((router) => router.dispose()));

function request(data: Record<string, string>, extras: [string, string][] = []) {
    const body = new FormData();
    Object.entries(data).forEach(([key, value]) => body.set(key, value));
    extras.forEach(([key, value]) => body.append(key, value));
    return { request: new Request("http://localhost/admin/matches/12", { method: "POST", body }), params: { id: "12" } } as never;
}

it("guards direct detail loads and writes before accessing the API", async () => {
    const denial = new Response(null, { status: 403 });
    vi.mocked(requireAdmin).mockRejectedValue(denial);
    await expect(clientLoader({ request: new Request("http://localhost"), params: { id: "12" } } as never)).rejects.toBe(denial);
    await expect(clientAction(request({ intent: "status", gameStatus: "PLAYING" }))).rejects.toBe(denial);
    expect(getMatchById).not.toHaveBeenCalled();
    expect(updateMatchStatus).not.toHaveBeenCalled();
});

it("loads the requested search page using URL filters and the cancellation signal", async () => {
    vi.mocked(getMatchesPage).mockResolvedValue({ content: [], number: 2, totalElements: 0, totalPages: 0, last: true, size: 10 });
    const req = new Request("http://localhost/admin/matches?q=Home&status=PLAYING&page=2");
    await listLoader({ request: req } as never);
    expect(requireAdmin).toHaveBeenCalled();
    expect(getMatchesPage).toHaveBeenCalledWith(2, 10, { query: "Home", status: "PLAYING", signal: req.signal });
});

it("keeps search filters in pagination links and opens the selected match", async () => {
    function Component() {
        const detail = match();
        return <MatchOperationsPage loaderData={{ query: "Home", status: "PLAYING", matches: {
            content: [{ ...detail, homeTeam: "Home", awayTeam: "Away", homeTeamId: 1, awayTeamId: 2, competitionId: 3 }],
            number: 1, size: 10, totalElements: 25, totalPages: 3, last: false,
        } }} />;
    }
    const router = createMemoryRouter([{ path: "/admin/matches", Component }], { initialEntries: ["/admin/matches?q=Home&status=PLAYING&page=1"] });
    routers.push(router);
    render(<RouterProvider router={router} />);
    expect(await screen.findByLabelText("Team or player")).toHaveValue("Home");
    expect(screen.getByLabelText("Status")).toHaveValue("PLAYING");
    expect(screen.getByRole("link", { name: "Next" })).toHaveAttribute("href", "/admin/matches?q=Home&status=PLAYING&page=2");
    expect(screen.getByRole("link", { name: "Previous" })).toHaveAttribute("href", "/admin/matches?q=Home&status=PLAYING&page=0");
    expect(screen.getByRole("link", { name: /Home vs Away/ })).toHaveAttribute("href", "/admin/matches/12");
});

it("serializes five-set tennis scores with completed and in-progress sets", async () => {
    const result = await clientAction(request({ intent: "score", scoreRule: "TENNIS", bestOfSets: "5", "completed-0": "on" }, [
        ["homeGames", "6"], ["awayGames", "4"], ["homeGames", "2"], ["awayGames", "1"],
    ]));
    expect(result.ok).toBe(true);
    expect(updateMatchScore).toHaveBeenCalledWith(12, { bestOfSets: 5, score: { homeTotal: null, awayTotal: null, sets: [
        { homeGames: 6, awayGames: 4, completed: true }, { homeGames: 2, awayGames: 1, completed: false },
    ] } });
});

it.each(["", "-1", "1.5", "NaN"])("rejects invalid totals (%s) before sending a request", async (homeTotal) => {
    expect((await clientAction(request({ intent: "score", homeTotal, awayTotal: "0" }))).ok).toBe(false);
    expect(updateMatchScore).not.toHaveBeenCalled();
});

function renderDetail(initial: MatchViewDTO) {
    let current = initial;
    vi.mocked(getMatchById).mockImplementation(async () => current);
    function Component() {
        const loaderData = useLoaderData() as Awaited<ReturnType<typeof clientLoader>>;
        return <MatchOperationsDetail loaderData={loaderData} />;
    }
    const router = createMemoryRouter([{ path: "/admin/matches/:id", loader: clientLoader, action: clientAction, Component }], { initialEntries: ["/admin/matches/12"] });
    routers.push(router);
    render(<RouterProvider router={router} />);
    return (next: MatchViewDTO) => { current = next; };
}

it("revalidates the saved result after a status action", async () => {
    const initial = match();
    const replace = renderDetail(initial);
    vi.mocked(updateMatchStatus).mockImplementation(async () => { replace({ ...initial, gameStatus: "PLAYING", score: { homeTotal: 0, awayTotal: 0, sets: [] } }); return {} as never; });
    fireEvent.change(await screen.findByLabelText("Next status"), { target: { value: "PLAYING" } });
    fireEvent.click(screen.getByRole("button", { name: "Update status" }));
    expect(await screen.findByText("Match status updated.")).toBeInTheDocument();
    await waitFor(() => expect(screen.getByText("Live", { selector: ".match-status" })).toBeInTheDocument());
    expect(updateMatchStatus).toHaveBeenCalledWith(12, { gameStatus: "PLAYING" });
});

it("preserves score input and exposes backend validation errors", async () => {
    renderDetail(match({ scoreRule: "BASKETBALL", gameStatus: "PLAYING" }));
    vi.mocked(updateMatchScore).mockRejectedValue(new Error("A finished basketball match requires a winner."));
    const home = await screen.findByLabelText("Home");
    fireEvent.change(home, { target: { value: "80" } });
    fireEvent.click(screen.getByRole("button", { name: "Save score" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("requires a winner");
    expect(home).toHaveValue(80);
});

it("edits tennis sets with controls for adding and removing the last set", async () => {
    renderDetail(match({ scoreRule: "TENNIS", bestOfSets: 5, gameStatus: "PLAYING" }));
    const completed = await screen.findByLabelText("Set 1 completed");
    expect(screen.getByRole("button", { name: "Add set" })).toBeDisabled();
    fireEvent.click(completed);
    fireEvent.click(screen.getByRole("button", { name: "Add set" }));
    expect(screen.getByRole("group", { name: "Set 2" })).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Remove last set" }));
    expect(screen.queryByRole("group", { name: "Set 2" })).not.toBeInTheDocument();
    const group = screen.getByRole("group", { name: "Set 1" });
    expect(within(group).getAllByRole("spinbutton")).toHaveLength(2);
});

it("keeps cancelled matches read-only", async () => {
    renderDetail(match({ gameStatus: "CANCELLED" }));
    expect(await screen.findByRole("button", { name: "Save score" })).toBeDisabled();
    expect(screen.queryByLabelText("Next status")).not.toBeInTheDocument();
});

it("refresh discards the draft even when the saved score has not changed", async () => {
    renderDetail(match({ gameStatus: "PLAYING" }));
    fireEvent.change(await screen.findByLabelText("Home"), { target: { value: "4" } });
    fireEvent.click(screen.getByRole("button", { name: "Refresh match" }));
    await waitFor(() => expect(screen.getByLabelText("Home")).toHaveValue(0));
});

it.each(["SCHEDULED", "POSTPONED", "CANCELLED"])("blocks score editing for %s matches", async (gameStatus) => {
    renderDetail(match({ gameStatus }));
    expect(await screen.findByRole("button", { name: "Save score" })).toBeDisabled();
    expect(screen.getByLabelText("Home")).toBeDisabled();
});

it.each(["LIVE", "PLAYING", "FINISHED"])("allows score editing for %s matches", async (gameStatus) => {
    renderDetail(match({ gameStatus }));
    expect(await screen.findByRole("button", { name: "Save score" })).toBeEnabled();
    expect(screen.getByText("Current status").parentElement).toHaveTextContent(gameStatus === "FINISHED" ? "Finished" : "Live");
});

it("dismisses feedback five seconds after an action", async () => {
    renderDetail(match({ gameStatus: "PLAYING" }));
    fireEvent.click(await screen.findByRole("button", { name: "Save score" }));
    expect(await screen.findByText("Score saved.")).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByText("Score saved.")).not.toBeInTheDocument(), { timeout: 6500 });
}, 8000);

it("shows the last editor and modification time in the match detail", async () => {
    renderDetail(match({ gameStatus: "PLAYING", lastModifiedBy: "ActualAdmin", lastModifiedAt: "2026-12-05T12:00:00" }));
    const modification = await screen.findByLabelText("Last modification");
    expect(modification).toHaveTextContent("ActualAdmin");
    expect(modification.querySelector("time")).toHaveAttribute("datetime", "2026-12-05T12:00:00Z");
});

it("locks manual edits while provider synchronization is enabled and exposes pause", async () => {
    renderDetail(match({ gameStatus: "PLAYING", synchronization: { matchId: 12, provider: "FOOTBALL_DATA", paused: false, stale: false, lastSuccessfulSyncAt: "2026-12-09T12:00:00Z" } }));
    expect(await screen.findByRole("button", { name: "Pause synchronization" })).toBeEnabled();
    expect(screen.getByRole("button", { name: "Save score" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Update status" })).toBeDisabled();
    fireEvent.click(screen.getByRole("button", { name: "Pause synchronization" }));
    await waitFor(() => expect(setMatchSyncPaused).toHaveBeenCalledWith(12, true));
});
it("permits manual correction when paused and disables provider fetch", async () => {
    renderDetail(match({ gameStatus: "PLAYING", synchronization: { matchId: 12, provider: "FOOTBALL_DATA", paused: true, stale: true, lastSuccessfulSyncAt: null } }));
    expect(await screen.findByRole("button", { name: "Synchronize now" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Save score" })).toBeEnabled();
    expect(screen.getByRole("button", { name: "Resume synchronization" })).toBeEnabled();
});
it.each(["UPDATED", "UNCHANGED", "CONFLICT", "MISSING_FROM_FEED", "WRITE_FAILED", "PAUSED", "INCOMPLETE_SCORE", "UNSUPPORTED_STATUS"] as const)("reports the actual %s synchronization outcome", async outcome => {
    vi.mocked(synchronizeMatch).mockResolvedValue([{ matchId: 12, outcome }]);
    const result = await clientAction(request({ intent: "sync" }));
    expect(result.ok).toBe(["UPDATED", "UNCHANGED"].includes(outcome));
    expect(result.message).toBeTruthy();
});
it("surfaces provider HTTP errors and guards synchronization actions", async () => {
    vi.mocked(synchronizeMatch).mockRejectedValue(new Error("Provider rate limit reached."));
    expect(await clientAction(request({ intent: "sync" }))).toEqual({ ok: false, message: "Provider rate limit reached." });
    vi.mocked(requireAdmin).mockRejectedValue(new Response(null, { status: 403 }));
    await expect(clientAction(request({ intent: "resume-sync" }))).rejects.toBeInstanceOf(Response);
    expect(setMatchSyncPaused).not.toHaveBeenCalled();
});
it("sends an explicit resume without invoking the provider", async () => {
    expect((await clientAction(request({ intent: "resume-sync" }))).ok).toBe(true);
    expect(setMatchSyncPaused).toHaveBeenCalledWith(12, false);
    expect(synchronizeMatch).not.toHaveBeenCalled();
});
