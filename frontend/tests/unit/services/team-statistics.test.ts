import { afterEach, expect, it, vi } from "vitest";
import { backfillStatistics, getBackfillSeasons, getStatisticsScopes, getTeamStatistics } from "../../../app/services/team-statistics-service";
afterEach(() => vi.unstubAllGlobals());
it("sends both scope parameters to the local API and forwards cancellation", async () => {
  const fetchMock = vi.fn<typeof fetch>().mockImplementation(async () => Response.json({ wins: 2 }));
  vi.stubGlobal("fetch", fetchMock);
  const request = new AbortController();
  await expect(getTeamStatistics(7, 3, 2026, request.signal)).resolves.toEqual({ wins: 2 });
  expect(fetchMock).toHaveBeenCalledWith("/api/v1/teams/7/statistics?competitionId=3&season=2026", expect.objectContaining({ signal: request.signal }));
  await getStatisticsScopes(7, request.signal);
  expect(fetchMock).toHaveBeenLastCalledWith("/api/v1/teams/7/statistics/scopes", expect.objectContaining({ signal: request.signal }));
});

it("requests saved seasons and posts a scoped bounded backfill without a provider request", async () => {
  const fetchMock = vi.fn<typeof fetch>().mockImplementation(async input => String(input).endsWith("/auth/csrf")
    ? Response.json({ headerName: "X-XSRF-TOKEN", token: "test-csrf-token" })
    : Response.json({ processed: 1, nextAfterId: 10, hasMore: false }));
  vi.stubGlobal("fetch", fetchMock);
  const signal = new AbortController().signal;
  await getBackfillSeasons(3, signal);
  expect(fetchMock).toHaveBeenLastCalledWith("/api/v1/admin/statistics/seasons?competitionId=3", expect.objectContaining({ signal }));
  await backfillStatistics(3, 2026, 7, signal);
  expect(fetchMock).toHaveBeenLastCalledWith("/api/v1/admin/statistics/backfill?competitionId=3&season=2026&afterId=7&limit=100",
    expect.objectContaining({ method: "POST", signal }));
});
