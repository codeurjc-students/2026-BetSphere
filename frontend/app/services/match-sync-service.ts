import { apiJson } from "./api-client";
import type { MatchSyncDTO, MatchSyncOutcome } from "../dtos/MatchSyncDTO";

const base = "/api/v1/admin/imports/matches";
export function setMatchSyncPaused(id: number, paused: boolean): Promise<MatchSyncDTO> {
    return apiJson<MatchSyncDTO>(`${base}/${id}/sync-control`, {
        method: "PUT", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ paused }),
    });
}
export function synchronizeMatch(id: number): Promise<{ matchId: number; outcome: MatchSyncOutcome }[]> {
    return apiJson(`${base}/sync`, {
        method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ matchIds: [id] }),
    });
}
