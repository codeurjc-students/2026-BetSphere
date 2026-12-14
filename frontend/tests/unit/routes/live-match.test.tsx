import { act, fireEvent, render, screen } from "@testing-library/react";
import MatchList from "../../../app/routes/matches";
import { MemoryRouter, createMemoryRouter, RouterProvider } from "react-router";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import MatchPage from "../../../app/routes/match";
import FixtureExplorer from "../../../app/components/FixtureExplorer";
import { getMatchById, getMatchesPage } from "../../../app/services/match-service";
import type { MatchViewDTO } from "../../../app/dtos/MatchViewDTO";
import type { MatchDTO } from "../../../app/dtos/MatchDTO";
vi.mock("../../../app/services/match-service", () => ({ getMatchById: vi.fn(), getMatchesPage: vi.fn() }));
beforeEach(() => { vi.useFakeTimers(); Object.defineProperty(document, "hidden", { configurable: true, value: false }); });
afterEach(() => { vi.useRealTimers(); vi.resetAllMocks(); });
const tick = () => act(async () => { await vi.advanceTimersByTimeAsync(30_000); });

it("updates the public score and freshness without reloading the page", async () => {
    const match: MatchViewDTO = { id: 7, homeTeam: null, awayTeam: null, homeTeamName: "Home", awayTeamName: "Away", competition: null,
        matchDate: "2026-12-09T12:00:00", homeOdds: null, awayOdds: null, drawOdds: null, gameStatus: "PLAYING", scoreRule: "FOOTBALL", bestOfSets: null,
        finishedAt: null, lastModifiedBy: null, lastModifiedAt: null, score: { homeTotal: 0, awayTotal: 0, sets: [] },
        synchronization: { matchId: 7, provider: "FOOTBALL_DATA", paused: false, stale: true, lastSuccessfulSyncAt: null } };
    vi.mocked(getMatchById).mockResolvedValue({ ...match, gameStatus: "FINISHED", score: { homeTotal: 2, awayTotal: 1, sets: [] }, synchronization: { ...match.synchronization!, stale: false, lastSuccessfulSyncAt: "2026-12-09T12:30:00Z" } });
    const router = createMemoryRouter([{ path: "/match/7", element: <MatchPage loaderData={{ match, user: null, comparison: { matchId: 7, data: null, failed: false } }} /> }], { initialEntries: ["/match/7"] });
    const { unmount } = render(<RouterProvider router={router} />);
    expect(screen.getByLabelText("Score 0 – 0")).toBeInTheDocument();
    await tick();
    expect(screen.getByLabelText("Score 2 – 1")).toBeInTheDocument();
    expect(screen.getByRole("status")).toHaveTextContent("Data up to date");
    await tick();
    expect(getMatchById).toHaveBeenCalledTimes(1);
    unmount(); router.dispose();
});

it("keeps list search, filters and expanded rows through score refreshes", async () => {
    const matches = Array.from({ length: 12 }, (_, index) => ({ id: index + 1, homeTeam: "Home " + index, awayTeam: "Away", gameStatus: "PLAYING", matchDate: "2026-12-09T12:00:00", score: null }) as MatchDTO);
    const refresh = vi.fn().mockResolvedValue(matches.map(row => ({ ...row, score: { homeTotal: 1, awayTotal: 0, sets: [] } })));
    render(<MemoryRouter><FixtureExplorer matches={matches} refreshMatches={refresh} /></MemoryRouter>);
    fireEvent.change(screen.getByRole("searchbox"), { target: { value: "Home" } });
    fireEvent.click(screen.getByRole("button", { name: /Load more/ }));
    expect(screen.getByRole("link", { name: "Home 11 vs Away" })).toBeInTheDocument();
    await tick();
    expect(screen.getByRole("searchbox")).toHaveValue("Home");
    expect(screen.getByRole("button", { name: "All" })).toHaveAttribute("aria-pressed", "true");
    expect(screen.getByRole("link", { name: "Home 11 vs Away" })).toBeInTheDocument();
    expect(screen.getAllByText("Score 1 – 0")).toHaveLength(12);
});

it("updates pagination metadata when new fixtures become available", async () => {
    const row = { id: 1, homeTeam: "Home", awayTeam: "Away", gameStatus: "PLAYING", matchDate: "2026-12-09T12:00:00", score: null } as MatchDTO;
    const page = { content: [row], number: 0, size: 10, totalElements: 1, totalPages: 1, last: true };
    vi.mocked(getMatchesPage).mockResolvedValue({ ...page, totalElements: 20, totalPages: 2, last: false });
    const router = createMemoryRouter([{ path: "/matches", element: <MatchList loaderData={{ ...page, filters: { query: "", filter: "All", date: null } }} /> }], { initialEntries: ["/matches"] });
    const { unmount } = render(<RouterProvider router={router} />);
    expect(screen.queryByRole("button", { name: "Load more" })).not.toBeInTheDocument();
    await tick();
    expect(screen.getByRole("button", { name: "Load more" })).toBeInTheDocument();
    expect(getMatchesPage).toHaveBeenCalledWith(0, 10, { query: "", status: undefined, date: undefined, signal: expect.any(AbortSignal) });
    unmount();
    router.dispose();
});
