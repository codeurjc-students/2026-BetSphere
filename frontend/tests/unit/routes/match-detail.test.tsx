import { act, fireEvent, render, screen } from "@testing-library/react";
import { createMemoryRouter, RouterProvider, useLoaderData } from "react-router";
import { afterEach, expect, it } from "vitest";
import MatchPage from "../../../app/routes/match";
import type { TeamDTO } from "../../../app/dtos/TeamDTO";
import { getRecentMatches } from "../../../app/services/recent-matches";

const routers: ReturnType<typeof createMemoryRouter>[] = [];
afterEach(() => routers.splice(0).forEach(router => router.dispose()));

it("formats available odds and shows a placeholder for missing odds", async () => {
  const homeTeam: TeamDTO = {
    id: 1, name: "Real Madrid", country: "Spain", logoUrl: null,
  };
  const match = {
    id: 1, homeTeam, awayTeam: { ...homeTeam, id: 2, name: "Barcelona" }, season: 2026, scoreRule: "FOOTBALL" as const,
    competition: {
      id: 1, name: "La Liga", country: "Spain", iconUrl: null,
      sport: { id: 1, name: "Football", iconUrl: null },
    },
    matchDate: "2026-12-01T20:00:00Z", gameStatus: "SCHEDULED",
    homeOdds: 2.1, drawOdds: null, awayOdds: 3.2,
  };

  let currentUser = null;
  const comparison = { matchId: 1, failed: false, data: [1, 2].map(teamId => ({
    teamId, competitionId: 1, season: 2026, supported: true, hasResults: true, totalMatches: 3, wins: 3, draws: 0, losses: 0,
    goalsFor: teamId === 1 ? 9 : 6, goalsAgainst: 0, goalDifference: 9, goalsForPerMatch: 3, goalsAgainstPerMatch: 0,
  })) };
  const router = createMemoryRouter([{ path: "/match/1", loader: () => ({ match, user: currentUser, comparison }),
    Component: () => <MatchPage loaderData={useLoaderData()} /> }], { initialEntries: ["/match/1"] });
  routers.push(router); render(<RouterProvider router={router} />);

  expect(await screen.findByRole("button", { name: "Odds 1 disabled" })).toHaveTextContent("2.10");
  expect(screen.getByRole("button", { name: "Odds X disabled" })).toHaveTextContent("—");

  fireEvent.click(await screen.findByRole("button", { name: "Goals for" }));
  expect(screen.getByRole("button", { name: "Goals for" })).toHaveAttribute("aria-pressed", "true");
  expect(screen.getByRole("progressbar", { name: "Real Madrid" })).toHaveAttribute("value", "9");
  expect(screen.getByRole("progressbar", { name: "Barcelona" })).toHaveAttribute("value", "6");

  fireEvent.click(screen.getByRole("button", { name: "Place a bet" }));
  expect(screen.getByText("Sign in to access virtual betting.")).toBeInTheDocument();
  expect(screen.getByRole("link", { name: "Sign In" })).toHaveAttribute("href", "/login?returnTo=%2Fmatch%2F1");

  const user = { id: 2, username: "fan", email: "fan@example.test", roles: [], birthDate: "1992-04-02", virtualBalance: 0 };
  currentUser = user;
  await act(async () => { await router.revalidate(); });
  expect(screen.getByText("Virtual betting will be available later.")).toBeInTheDocument();
  expect(screen.queryByRole("link", { name: "Sign In" })).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Match chat" }));
  expect(screen.getByText("Match chat will be available later.")).toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Generate AI analysis" }));
  expect(screen.getByText("AI analysis will be available later.")).toBeInTheDocument();
});

it.each([false, true])("reads retained-name fixtures without linked records (signed in: %s)", async (signedIn) => {
  window.localStorage.clear();
  const match = {
    id: 99, homeTeam: null, awayTeam: null, homeTeamName: "Legacy Home", awayTeamName: "Legacy Away", competition: null,
    matchDate: "2026-12-01T20:00:00Z", gameStatus: "SCHEDULED", homeOdds: 2.1, drawOdds: null, awayOdds: 3.2,
    score: null, scoreRule: null, bestOfSets: null, finishedAt: null, lastModifiedBy: null, lastModifiedAt: null,
  };
  const user = signedIn ? { id: 2, username: "fan", email: "fan@example.test", roles: [], birthDate: "1992-04-02", virtualBalance: 0 } : null;
  const router = createMemoryRouter([{ path: "/match/99", element: <MatchPage loaderData={{ match, user, comparison: { matchId: 99, data: null, failed: false } }} /> }], { initialEntries: ["/match/99"] });
  routers.push(router); render(<RouterProvider router={router} />);
  expect(await screen.findByRole("heading", { name: "Legacy Home vs Legacy Away" })).toBeInTheDocument();
  expect(screen.getByLabelText("Versus")).toHaveTextContent("VS");
  expect(screen.getByRole("region", { name: "Reference odds" })).toHaveTextContent("2.10");
  if (signedIn) expect(getRecentMatches(2)[0]).toMatchObject({ name: "Legacy Home vs Legacy Away", competition: "Unassigned competition" });
});
