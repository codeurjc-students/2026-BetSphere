import { render, screen } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router";
import { expect, it, vi } from "vitest";
import TeamPage from "../../../app/routes/team";

vi.mock("../../../app/services/team-statistics-service", () => ({
  getStatisticsScopes: vi.fn(async () => [{ competitionId: 3, competitionName: "La Liga", season: 2026 }]),
  getTeamStatistics: vi.fn(async () => ({ supported: true, hasResults: true, wins: 7, draws: 2, losses: 1, goalsFor: 22, goalsAgainst: 8, totalMatches: 10, goalDifference: 14 })),
}));

it("shows the team's scoped statistics and links back to its competition", async () => {
  const router = createMemoryRouter([{ path: "/team/1", element: <TeamPage loaderData={{
    team: {
      id: 1, name: "Real Madrid", country: "Spain", logoUrl: null,
    },
    competition: {
      id: 3, name: "La Liga", country: "Spain", iconUrl: null, teams: [], matches: [],
      sport: { id: 1, name: "Football", iconUrl: null },
    },
    statistics: { scopes: [{ competitionId: 3, competitionName: "La Liga", season: 2026 }], competitionId: 3, season: 2026,
      failed: false, data: { supported: true, hasResults: true, wins: 7, draws: 2, losses: 1, goalsFor: 22, goalsAgainst: 8, totalMatches: 10, goalDifference: 14 } },
  }} /> }], { initialEntries: ["/team/1"] });
  const { unmount } = render(<RouterProvider router={router} />);

  expect(screen.getByRole("heading", { name: "Real Madrid" })).toBeInTheDocument();
  expect(screen.getByRole("link", { name: /La Liga/ })).toHaveAttribute("href", "/competition/3");
  expect((await screen.findByText("Wins")).parentElement).toHaveTextContent("7Wins");
  expect(screen.getByText("Goals against").parentElement).toHaveTextContent("8Goals against");
  unmount(); router.dispose();
});
