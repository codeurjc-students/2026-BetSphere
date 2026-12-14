import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { createMemoryRouter, RouterProvider, useLoaderData } from "react-router";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import StatisticsBackfill, { clientAction, clientLoader } from "../../../app/routes/admin-statistics";
import { requireAdmin } from "../../../app/services/auth-guards";
import { getCompetitionOptions } from "../../../app/services/competition-service";
import { backfillStatistics, getBackfillSeasons } from "../../../app/services/team-statistics-service";

vi.mock("../../../app/services/auth-guards", () => ({ requireAdmin: vi.fn() }));
vi.mock("../../../app/services/competition-service", () => ({ getCompetitionOptions: vi.fn() }));
vi.mock("../../../app/services/team-statistics-service", () => ({ getBackfillSeasons: vi.fn(), backfillStatistics: vi.fn() }));
const football = { id: 1, name: "Football", iconUrl: null, scoreRule: "FOOTBALL" as const };
const league = { id: 3, name: "La Liga", country: "Spain", iconUrl: null, sport: football, defaultBestOfSets: null };
const routers: ReturnType<typeof createMemoryRouter>[] = [];
beforeEach(() => {
  vi.resetAllMocks();
  vi.mocked(getCompetitionOptions).mockResolvedValue([league, { ...league, id: 4, name: "Cup" },
    { ...league, id: 5, name: "Basketball league", sport: { ...football, scoreRule: "BASKETBALL" } }]);
  vi.mocked(getBackfillSeasons).mockImplementation(async id => id === 3 ? [2026, 2025] : [2024]);
  vi.mocked(backfillStatistics).mockResolvedValue({ processed: 2, nextAfterId: 7, hasMore: false });
});
afterEach(() => routers.splice(0).forEach(router => router.dispose()));
function renderPage(url = "/admin/statistics?competitionId=3&season=2025") {
  const router = createMemoryRouter([{ path: "/admin/statistics", loader: clientLoader, action: clientAction,
    Component: () => <StatisticsBackfill loaderData={useLoaderData()} /> }], { initialEntries: [url] });
  routers.push(router); render(<RouterProvider router={router} />); return router;
}
function request(fields: Record<string, string>, signal?: AbortSignal) {
  return { request: new Request("http://localhost/admin/statistics", { method: "POST", body: new URLSearchParams(fields), signal }) } as never;
}

it("keeps scope in the URL and offers only saved seasons and supported competitions", async () => {
  const router = renderPage();
  expect(await screen.findByLabelText("Season")).toHaveValue("2025");
  expect(screen.queryByRole("option", { name: "Basketball league" })).not.toBeInTheDocument();
  expect(backfillStatistics).not.toHaveBeenCalled();
  fireEvent.change(screen.getByLabelText("Competition"), { target: { value: "4" } });
  await waitFor(() => expect(screen.getByLabelText("Season")).toHaveValue("2024"));
  expect(screen.queryByRole("option", { name: "2025/26" })).not.toBeInTheDocument();
  expect(router.state.location.search).toContain("competitionId=4");
  await act(async () => { await router.navigate(-1); });
  expect(screen.getByLabelText("Season")).toHaveValue("2025");
  expect(backfillStatistics).not.toHaveBeenCalled();
});

it("processes every bounded batch for the chosen scope and can run again without a stale cursor", async () => {
  vi.mocked(backfillStatistics).mockResolvedValueOnce({ processed: 100, nextAfterId: 150, hasMore: true })
    .mockResolvedValueOnce({ processed: 2, nextAfterId: 160, hasMore: false });
  renderPage();
  fireEvent.click(await screen.findByRole("button", { name: "Backfill statistics" }));
  await screen.findByText("Backfill completed. 102 saved matches processed.");
  expect(backfillStatistics).toHaveBeenNthCalledWith(1, 3, 2025, 0, expect.any(AbortSignal));
  expect(backfillStatistics).toHaveBeenNthCalledWith(2, 3, 2025, 150, expect.any(AbortSignal));
  fireEvent.click(screen.getByRole("button", { name: "Backfill statistics" }));
  await screen.findByText("Backfill completed. 2 saved matches processed.");
  expect(backfillStatistics).toHaveBeenNthCalledWith(3, 3, 2025, 0, expect.any(AbortSignal));
});

it("shows pending feedback, prevents duplicate submissions and resumes after the last successful batch", async () => {
  let release!: () => void;
  vi.mocked(backfillStatistics).mockImplementationOnce(() => new Promise(resolve => {
    release = () => resolve({ processed: 100, nextAfterId: 150, hasMore: true });
  })).mockRejectedValueOnce(new Error("Temporarily unavailable"));
  renderPage();
  fireEvent.click(await screen.findByRole("button", { name: "Backfill statistics" }));
  expect(await screen.findByRole("button", { name: "Processing saved matches…" })).toBeDisabled();
  await act(async () => { release(); });
  expect(await screen.findByRole("alert")).toHaveTextContent("100 matches processed so far");
  fireEvent.click(screen.getByRole("button", { name: "Retry backfill" }));
  await screen.findByText("Backfill completed. 102 saved matches processed.");
  expect(backfillStatistics).toHaveBeenNthCalledWith(3, 3, 2025, 150, expect.any(AbortSignal));
});

it("does not offer backfill when no saved season exists", async () => {
  vi.mocked(getBackfillSeasons).mockResolvedValue([]);
  renderPage();
  await screen.findByText(/No matches with a saved season/);
  expect(screen.getByLabelText("Season")).toBeDisabled();
  expect(screen.queryByRole("button", { name: "Backfill statistics" })).not.toBeInTheDocument();
  expect(backfillStatistics).not.toHaveBeenCalled();
});

it("clears the previous report after switching to another scope", async () => {
  renderPage();
  fireEvent.click(await screen.findByRole("button", { name: "Backfill statistics" }));
  await screen.findByText("Backfill completed. 2 saved matches processed.");
  fireEvent.change(screen.getByLabelText("Season"), { target: { value: "2026" } });
  await waitFor(() => expect(screen.queryByText(/Backfill completed/)).not.toBeInTheDocument());
  expect(screen.getByLabelText("Season")).toHaveValue("2026");
});

it("validates malformed submissions and requires administrator access before calling the API", async () => {
  const result = await clientAction(request({ competitionId: "3", season: "bad" }));
  expect(result.complete).toBe(false); expect(backfillStatistics).not.toHaveBeenCalled();
  vi.mocked(requireAdmin).mockRejectedValue(new Response("Forbidden", { status: 403 }));
  await expect(clientAction(request({ competitionId: "3", season: "2026" }))).rejects.toMatchObject({ status: 403 });
  expect(backfillStatistics).not.toHaveBeenCalled();
});

it("stops scheduling batches when the router cancels the request", async () => {
  const controller = new AbortController();
  vi.mocked(backfillStatistics).mockImplementationOnce(async () => {
    controller.abort(); return { processed: 100, nextAfterId: 150, hasMore: true };
  });
  await expect(clientAction(request({ competitionId: "3", season: "2026" }, controller.signal))).rejects.toMatchObject({ name: "AbortError" });
  expect(backfillStatistics).toHaveBeenCalledTimes(1);
});
