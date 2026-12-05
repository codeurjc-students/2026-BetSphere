import { beforeEach, expect, it, vi } from "vitest";
import { apiFetch } from "../../../app/services/api-client";
import { updateMatchScore, updateMatchStatus } from "../../../app/services/match-service";

vi.mock("../../../app/services/api-client", () => ({ apiFetch: vi.fn(), throwRouteResponse: vi.fn() }));
beforeEach(() => vi.resetAllMocks());

it("uses the shared API client to send and return totals without losing score metadata", async () => {
    const payload = { score: { homeTotal: 82, awayTotal: 76, sets: [] } };
    const saved = { id: 8, ...payload, scoreRule: "BASKETBALL", finishedAt: null, bestOfSets: null };
    vi.mocked(apiFetch).mockResolvedValue(Response.json(saved));
    expect(await updateMatchScore(8, payload)).toEqual(saved);
    expect(apiFetch).toHaveBeenCalledWith("/api/v1/matches/8/score", {
        method: "PUT", headers: { "Content-Type": "application/json" }, body: JSON.stringify(payload),
    });
});

it("uses the shared API client for status updates and propagates validation failures", async () => {
    const error = new Error("The winner has not won the required number of sets.");
    vi.mocked(apiFetch).mockRejectedValue(error);
    await expect(updateMatchStatus(8, { gameStatus: "FINISHED" })).rejects.toBe(error);
    expect(apiFetch).toHaveBeenCalledWith("/api/v1/matches/8/status", {
        method: "PUT", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ gameStatus: "FINISHED" }),
    });
});
