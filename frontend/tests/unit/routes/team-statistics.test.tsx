import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { createMemoryRouter, RouterProvider, useLoaderData } from "react-router";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import TeamPage, { clientLoader as loadTeam } from "../../../app/routes/team";
import MatchPage, { clientLoader as loadMatch } from "../../../app/routes/match";
import MatchTeamComparison from "../../../app/components/MatchTeamComparison";
import type { TeamStatisticsDTO } from "../../../app/dtos/TeamStatisticsDTO";

vi.mock("../../../app/services/auth-guards", () => ({ optionalUser: vi.fn(async () => null) }));
const routers: ReturnType<typeof createMemoryRouter>[] = [];
const team = { id: 7, name: "Real Madrid", country: "Spain", logoUrl: null };
const away = { ...team, id: 8, name: "Barcelona" };
const competition = { id: 1, name: "La Liga", teams: [team, away], matches: [], sport: { id: 1, name: "Football", iconUrl: null } };
const scopes = [
  { competitionId: 1, competitionName: "La Liga", season: 2026 },
  { competitionId: 1, competitionName: "La Liga", season: 2025 },
  { competitionId: 2, competitionName: "Champions League", season: 2024 },
];
const sample = (competitionId = 1, season = 2026): TeamStatisticsDTO => ({
  teamId: 7, competitionId, season, supported: true, hasResults: true, totalMatches: 1,
  wins: 0, draws: 1, losses: 0, goalsFor: 0, goalsAgainst: 0, goalDifference: 0, goalsForPerMatch: 0, goalsAgainstPerMatch: 0,
});
const match = { id: 12, homeTeam: team, awayTeam: away, competition, season: 2026, scoreRule: "FOOTBALL", gameStatus: "FINISHED",
  matchDate: "2026-12-01T20:00:00", score: { homeTotal: 0, awayTotal: 0, sets: [] }, homeOdds: null, drawOdds: null, awayOdds: null };
const fetchMock = vi.fn<typeof fetch>();
async function reply(input: RequestInfo | URL) {
  const url = new URL(String(input), "http://localhost");
  if (url.pathname === "/api/v1/teams/7/statistics/scopes") return Response.json(scopes);
  if (url.pathname.endsWith("/statistics")) return Response.json(sample(Number(url.searchParams.get("competitionId")), Number(url.searchParams.get("season"))));
  if (url.pathname === "/api/v1/teams/7") return Response.json(team);
  if (url.pathname === "/api/v1/matches/12") return Response.json(match);
  if (url.pathname === "/api/v1/competitions/") return Response.json([competition]);
  throw new Error(`Unexpected request: ${url}`);
}
beforeEach(() => { fetchMock.mockReset().mockImplementation(reply); vi.stubGlobal("fetch", fetchMock); });
afterEach(() => { routers.splice(0).forEach(router => router.dispose()); vi.unstubAllGlobals(); });
function renderTeam(entry = "/team/7") {
  const router = createMemoryRouter([{ path: "/team/:id", loader: loadTeam,
    Component: () => <TeamPage loaderData={useLoaderData() as Awaited<ReturnType<typeof loadTeam>>} /> }], { initialEntries: [entry] });
  routers.push(router);
  return { router, ...render(<RouterProvider router={router} />) };
}

it("keeps filters in the URL, resets an incompatible season and restores them on back, forward and reload", async () => {
  const { router, unmount } = renderTeam("/team/7?competitionId=1&season=2025&view=all");
  expect(await screen.findByLabelText("Season")).toHaveValue("2025");
  fireEvent.change(screen.getByLabelText("Competition"), { target: { value: "2" } });
  await waitFor(() => expect(router.state.location.search).toContain("season=2024"));
  expect(router.state.location.search).toContain("competitionId=2");
  expect(router.state.location.search).toContain("view=all");
  expect(screen.getByLabelText("Season")).toHaveValue("2024");
  expect(screen.queryByRole("option", { name: "2025/26" })).not.toBeInTheDocument();
  await act(async () => { await router.navigate(-1); });
  expect(screen.getByLabelText("Competition")).toHaveValue("1");
  expect(screen.getByLabelText("Season")).toHaveValue("2025");
  await act(async () => { await router.navigate(1); });
  const url = router.state.location.pathname + router.state.location.search;
  unmount(); router.dispose();
  renderTeam(url);
  expect(await screen.findByLabelText("Competition")).toHaveValue("2");
  expect(screen.getByLabelText("Season")).toHaveValue("2024");
});

it("lets React Router cancel a superseded loader and discard its late response", async () => {
  const { router } = renderTeam();
  await screen.findByText("Wins");
  let release!: (value: Response) => void;
  let cancelled: AbortSignal | undefined;
  fetchMock.mockImplementation(async (input, init) => {
    const url = String(input);
    if (url.endsWith("statistics?competitionId=1&season=2025")) {
      cancelled = init?.signal as AbortSignal;
      return new Promise(resolve => { release = resolve; });
    }
    if (url.endsWith("statistics?competitionId=2&season=2024")) return Response.json({ ...sample(2, 2024), wins: 9 });
    return reply(input);
  });
  fireEvent.change(screen.getByLabelText("Season"), { target: { value: "2025" } });
  await waitFor(() => expect(cancelled).toBeDefined());
  fireEvent.change(screen.getByLabelText("Competition"), { target: { value: "2" } });
  expect((await screen.findByText("Wins")).parentElement).toHaveTextContent("9Wins");
  expect(cancelled?.aborted).toBe(true);
  await act(async () => { release(Response.json({ ...sample(), wins: 99 })); });
  expect(screen.getByText("Wins").parentElement).toHaveTextContent("9Wins");
  expect(router.state.location.search).toContain("competitionId=2");
});

it("revalidates after a failure, keeps the profile usable and distinguishes an empty sample from zero goals", async () => {
  let requests = 0;
  fetchMock.mockImplementation(async input => {
    if (String(input).endsWith("/statistics?competitionId=1&season=2026")) {
      if (++requests === 1) return Response.json({ error: "Unavailable" }, { status: 503 });
      return Response.json({ ...sample(), hasResults: false, totalMatches: 0 });
    }
    return reply(input);
  });
  renderTeam();
  fireEvent.click(await screen.findByRole("button", { name: "Retry statistics" }));
  expect(screen.getByRole("heading", { name: "Real Madrid" })).toBeInTheDocument();
  await screen.findByText("No completed results are available for this competition and season.");
  fireEvent.change(screen.getByLabelText("Season"), { target: { value: "2025" } });
  expect((await screen.findByText("Goals for")).parentElement).toHaveTextContent("0Goals for");
});

it("keeps empty scope lists usable without inventing a season or requesting a summary", async () => {
  fetchMock.mockImplementation(async input => String(input).endsWith("statistics/scopes") ? Response.json([]) : reply(input));
  renderTeam();
  await screen.findByText("No competition and season statistics are available yet.");
  expect(fetchMock.mock.calls.some(([url]) => String(url).includes("/statistics?"))).toBe(false);
});

it("normalizes invalid bookmarked filters in the loader before querying the API", async () => {
  renderTeam("/team/7?competitionId=999&season=wrong");
  await screen.findByText("Wins");
  expect(screen.getByLabelText("Competition")).toHaveValue("1");
  expect(screen.getByLabelText("Season")).toHaveValue("2026");
  expect(fetchMock.mock.calls.some(([url]) => String(url).endsWith("statistics?competitionId=1&season=2026"))).toBe(true);
});

it("retries match comparison through its route loader without losing the score", async () => {
  let fail = true;
  fetchMock.mockImplementation(async input => String(input).includes("/statistics?") && fail
    ? Response.json({ error: "Unavailable" }, { status: 503 }) : reply(input));
  const router = createMemoryRouter([{ path: "/match/:id", loader: loadMatch,
    Component: () => <MatchPage loaderData={useLoaderData() as Awaited<ReturnType<typeof loadMatch>>} /> }], { initialEntries: ["/match/12"] });
  routers.push(router); render(<RouterProvider router={router} />);
  const retry = await screen.findByRole("button", { name: "Retry comparison" });
  expect(screen.getByLabelText("Score 0 – 0")).toBeInTheDocument();
  fail = false; fireEvent.click(retry);
  await screen.findByRole("button", { name: "Goals for" });
  expect(screen.getByLabelText("Score 0 – 0")).toBeInTheDocument();
  expect(router.state.location.search).toBe("");
});

it("does not display football metrics for another sport or an unassigned season", () => {
  const props = { home: team, away, competitionName: "League", data: null, failed: false, busy: false, onRetry: vi.fn() };
  const { rerender } = render(<MatchTeamComparison {...props} season={2026} football={false} />);
  expect(screen.queryByText("Goals for")).not.toBeInTheDocument();
  rerender(<MatchTeamComparison {...props} football season={null} />);
  expect(screen.getByText(/until this match has an assigned season/)).toBeInTheDocument();
  expect(fetchMock).not.toHaveBeenCalled();
});
