import { beforeEach, expect, it, vi } from "vitest";
import { apiJson } from "../../../app/services/api-client";
import { setMatchSyncPaused, synchronizeMatch } from "../../../app/services/match-sync-service";
vi.mock("../../../app/services/api-client", () => ({ apiJson: vi.fn() }));
beforeEach(() => vi.resetAllMocks());
it("uses local IDs and the shared authenticated CSRF client", async () => {
    vi.mocked(apiJson).mockResolvedValue([{ matchId: 12, outcome: "UPDATED" }]);
    expect(await synchronizeMatch(12)).toEqual([{ matchId: 12, outcome: "UPDATED" }]);
    expect(apiJson).toHaveBeenCalledWith("/api/v1/admin/imports/matches/sync", {
        method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ matchIds: [12] }),
    });
});
it("sends an explicit pause and propagates provider errors", async () => {
    const error = new Error("Provider unavailable");
    vi.mocked(apiJson).mockRejectedValue(error);
    await expect(setMatchSyncPaused(12, true)).rejects.toBe(error);
    expect(apiJson).toHaveBeenCalledWith("/api/v1/admin/imports/matches/12/sync-control", {
        method: "PUT", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ paused: true }),
    });
});
