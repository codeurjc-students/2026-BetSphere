import { beforeEach, expect, it, vi } from "vitest";
import { ApiError, apiFetch, apiJson } from "../../../app/services/api-client";
import { configureCompetitionMapping, getCompetitionMapping, getMappingResetPreview, importCalendar, linkImportedTeam, resetCompetitionMapping } from "../../../app/services/calendar-import-service";

vi.mock("../../../app/services/api-client", async (original) => ({ ...await original<object>(), apiJson: vi.fn(), apiFetch: vi.fn() }));
beforeEach(() => vi.resetAllMocks());

it("reads cleanup preview and sends explicit confirmation through the shared client without parsing a 204 body", async () => {
    vi.mocked(apiFetch).mockResolvedValue(new Response(null, { status: 204 }));
    await getMappingResetPreview(3);
    await resetCompetitionMapping(3, "confirmation", "SA", [7]);
    expect(apiJson).toHaveBeenCalledWith("/api/v1/admin/imports/competitions/3/mapping/reset-preview");
    expect(apiFetch).toHaveBeenCalledWith("/api/v1/admin/imports/competitions/3/mapping", {
        method: "DELETE", headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ confirmationToken: "confirmation", confirmedCode: "SA", detachTeamIds: [7] }),
    });
});

it("treats a missing mapping as initial setup, propagating all other errors", async () => {
    vi.mocked(apiJson).mockRejectedValueOnce(new ApiError("Not configured", 404));
    expect(await getCompetitionMapping(3)).toBeNull();
    const forbidden = new ApiError("Forbidden", 403);
    vi.mocked(apiJson).mockRejectedValue(forbidden);
    await expect(getCompetitionMapping(3)).rejects.toBe(forbidden);
});

it("passes the cancellation signal and returns the saved mapping", async () => {
    const signal = new AbortController().signal;
    const mapping = { competitionId: 3, provider: "FOOTBALL_DATA", competitionCode: "PD" };
    vi.mocked(apiJson).mockResolvedValue(mapping);
    expect(await getCompetitionMapping(3, signal)).toEqual(mapping);
    expect(apiJson).toHaveBeenCalledWith("/api/v1/admin/imports/competitions/3/mapping", { signal });
});

it("sends mapping, season and team link contracts through the authenticated CSRF-aware client", async () => {
    await configureCompetitionMapping(3, "PD");
    await importCalendar(3, 2026);
    await linkImportedTeam(3, "provider/id?", 7);
    expect(apiJson).toHaveBeenNthCalledWith(1, "/api/v1/admin/imports/competitions/3/mapping", {
        method: "PUT", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ provider: "FOOTBALL_DATA", competitionCode: "PD" }),
    });
    expect(apiJson).toHaveBeenNthCalledWith(2, "/api/v1/admin/imports/competitions/3/calendar", {
        method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ season: 2026 }),
    });
    expect(apiJson).toHaveBeenNthCalledWith(3, "/api/v1/admin/imports/competitions/3/teams/provider%2Fid%3F", {
        method: "PUT", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ teamId: 7 }),
    });
});
