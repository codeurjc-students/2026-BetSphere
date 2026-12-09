import type { MatchDTO } from "../dtos/MatchDTO";
import type { MatchInputDTO } from "../dtos/MatchInputDTO";
import type { MatchViewDTO } from "../dtos/MatchViewDTO";
import type { PageDTO } from "../dtos/PageDTO";
import type { MatchScoreUpdateDTO, MatchStatusDTO } from "../dtos/MatchScoreDTO";
import { apiFetch, throwRouteResponse } from "./api-client";

const API_URL = "/api/v1/matches"

export async function getMatches(): Promise<MatchDTO[]>{
    const res = await apiFetch(`${API_URL}/?page=0&size=10000`);
    const page = await res.json();
    return Array.isArray(page) ? page : page.content;
}

export async function getMatchesPage(
    page = 0, size = 10, filters: { query?: string; status?: string; date?: string; signal?: AbortSignal } = {},
): Promise<PageDTO<MatchDTO>> {
    const params = new URLSearchParams({ page: String(page), size: String(size) });
    if (filters.query?.trim()) params.set("q", filters.query.trim());
    if (filters.status) params.set("status", filters.status);
    if (filters.date) {
        params.set("date", filters.date);
        params.append("sort", "matchDate,asc");
        params.append("sort", "id,asc");
    }
    const res = await apiFetch(`${API_URL}/?${params}`, { signal: filters.signal });
    return res.json();
}

export async function getMatchById(id: number, signal?: AbortSignal): Promise<MatchViewDTO> {
    try {
        const res = await apiFetch(`${API_URL}/${id}`, { signal });
        return res.json();
    } catch (error) {
        throwRouteResponse(error, "Could not load match.");
    }
}

export async function getByCompetition(competitionId: number, signal?: AbortSignal): Promise<MatchDTO[]> {
    const res = await apiFetch(`${API_URL}/by-competition/${competitionId}`, { signal });
    return res.json();
}

export async function addMatch(match: MatchInputDTO): Promise<MatchDTO> {
    const res = await apiFetch(`${API_URL}/`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(match) });
    return res.json();
}

export async function updateMatch(id: number, match: MatchInputDTO): Promise<MatchDTO> {
    const res = await apiFetch(`${API_URL}/${id}`, { method: "PUT", headers: { "Content-Type": "application/json" }, body: JSON.stringify(match) });
    return res.json();
}

export async function deleteMatch(id: number): Promise<void> {
    await apiFetch(`${API_URL}/${id}`, { method: "DELETE" });
}

export async function updateMatchScore(id: number, payload: MatchScoreUpdateDTO): Promise<MatchDTO> {
    const res = await apiFetch(`${API_URL}/${id}/score`, {
        method: "PUT", headers: { "Content-Type": "application/json" }, body: JSON.stringify(payload),
    });
    return res.json();
}

export async function updateMatchStatus(id: number, payload: MatchStatusDTO): Promise<MatchDTO> {
    const res = await apiFetch(`${API_URL}/${id}/status`, {
        method: "PUT", headers: { "Content-Type": "application/json" }, body: JSON.stringify(payload),
    });
    return res.json();
}
