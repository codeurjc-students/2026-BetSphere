import { act, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { afterEach, expect, it, vi } from "vitest";
import FixtureSchedule from "../../../app/components/FixtureSchedule";
import type { MatchDTO } from "../../../app/dtos/MatchDTO";
import { moveDate, todayDate } from "../../../app/services/match-calendar";

afterEach(() => vi.useRealTimers());
const row = (id: number, date: string) => ({ id, homeTeam: "Home " + id, awayTeam: "Away", gameStatus: "PLAYING", matchDate: date + "T18:00:00", score: null }) as MatchDTO;

it("reuses today, day navigation and all-date status filters for loaded calendars", () => {
    const today = todayDate();
    render(<MemoryRouter><FixtureSchedule matches={[row(1, today), row(2, moveDate(today, 1))]} refreshMatches={vi.fn()} /></MemoryRouter>);
    expect(screen.getByRole("link", { name: "Home 1 vs Away" })).toBeInTheDocument();
    expect(screen.queryByRole("link", { name: "Home 2 vs Away" })).not.toBeInTheDocument();
    fireEvent.change(screen.getByRole("searchbox"), { target: { value: "Home" } });
    fireEvent.click(screen.getByRole("button", { name: "Next day" }));
    expect(screen.getByRole("link", { name: "Home 2 vs Away" })).toBeInTheDocument();
    expect(screen.queryByRole("link", { name: "Home 1 vs Away" })).not.toBeInTheDocument();
    expect(screen.getByRole("searchbox")).toHaveValue("Home");
    fireEvent.click(screen.getByRole("button", { name: "All dates" }));
    expect(screen.getByRole("button", { name: "Finished" })).toBeInTheDocument();
    expect(screen.getAllByRole("link")).toHaveLength(2);
});

it("keeps live refresh working inside a selected calendar day", async () => {
    vi.useFakeTimers();
    Object.defineProperty(document, "hidden", { configurable: true, value: false });
    const today = todayDate();
    const fixture = row(1, today);
    const refresh = vi.fn().mockResolvedValue([{ ...fixture, score: { homeTotal: 2, awayTotal: 1, sets: [] } }]);
    render(<MemoryRouter><FixtureSchedule matches={[fixture]} refreshMatches={refresh} /></MemoryRouter>);
    await act(async () => { await vi.advanceTimersByTimeAsync(30_000); });
    expect(screen.getByRole("link", { name: "Home 1 vs Away" })).toHaveAccessibleDescription(/Score 2 – 1/);
    expect(screen.getByRole("button", { name: today, pressed: true })).toBeInTheDocument();
});
