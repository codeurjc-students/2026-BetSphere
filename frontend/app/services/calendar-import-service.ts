import type { CalendarImportResultDTO, CompetitionMappingDTO, MappingResetPreviewDTO, TeamLinkResultDTO } from "../dtos/CalendarImportDTO";
import { ApiError, apiFetch, apiJson } from "./api-client";

const API_URL = "/api/v1/admin/imports/competitions";
const jsonHeaders = { "Content-Type": "application/json" };

export function getMappingResetPreview(competitionId: number) {
    return apiJson<MappingResetPreviewDTO>(`${API_URL}/${competitionId}/mapping/reset-preview`);
}

export async function resetCompetitionMapping(competitionId: number, confirmationToken: string, confirmedCode: string, detachTeamIds: number[]) {
    await apiFetch(`${API_URL}/${competitionId}/mapping`, {
        method: "DELETE", headers: jsonHeaders, body: JSON.stringify({ confirmationToken, confirmedCode, detachTeamIds }),
    });
}

export async function getCompetitionMapping(competitionId: number, signal?: AbortSignal): Promise<CompetitionMappingDTO | null> {
    try {
        return await apiJson<CompetitionMappingDTO>(`${API_URL}/${competitionId}/mapping`, { signal });
    } catch (error) {
        if (error instanceof ApiError && error.status === 404) return null;
        throw error;
    }
}

export function configureCompetitionMapping(competitionId: number, competitionCode: string) {
    return apiJson<CompetitionMappingDTO>(`${API_URL}/${competitionId}/mapping`, {
        method: "PUT", headers: jsonHeaders, body: JSON.stringify({ provider: "FOOTBALL_DATA", competitionCode }),
    });
}

export function importCalendar(competitionId: number, season: number) {
    return apiJson<CalendarImportResultDTO>(`${API_URL}/${competitionId}/calendar`, {
        method: "POST", headers: jsonHeaders, body: JSON.stringify({ season }),
    });
}

export function linkImportedTeam(competitionId: number, externalTeamId: string, teamId: number) {
    return apiJson<TeamLinkResultDTO>(`${API_URL}/${competitionId}/teams/${encodeURIComponent(externalTeamId)}`, {
        method: "PUT", headers: jsonHeaders, body: JSON.stringify({ teamId }),
    });
}
