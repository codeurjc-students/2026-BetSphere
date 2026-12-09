import { act, renderHook, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { isOngoing, LIVE_REFRESH_MS, useLiveData } from "../../../app/hooks/useLiveData";
import MatchSynchronization from "../../../app/components/MatchSynchronization";

const initial = { id: 1, gameStatus: "PLAYING", score: "0–0" };
beforeEach(() => { vi.useFakeTimers(); Object.defineProperty(document, "hidden", { configurable: true, value: false }); });
afterEach(() => { vi.useRealTimers(); });
const tick = () => act(async () => { await vi.advanceTimersByTimeAsync(LIVE_REFRESH_MS); });

it("updates the score and stops polling after the final response", async () => {
    const load = vi.fn().mockResolvedValue({ ...initial, gameStatus: "FINISHED", score: "2–1" });
    const { result } = renderHook(() => useLiveData(initial, load, isOngoing));
    expect(load).not.toHaveBeenCalled();
    await tick();
    expect(result.current.data.score).toBe("2–1");
    await tick();
    expect(load).toHaveBeenCalledTimes(1);
});

it.each(["FINISHED", "CANCELLED"])("does not poll %s records", async gameStatus => {
    const data = { ...initial, gameStatus };
    const load = vi.fn();
    renderHook(() => useLiveData(data, load, isOngoing));
    await tick();
    expect(load).not.toHaveBeenCalled();
});

it("keeps the previous score on failure and clears the warning after recovery", async () => {
    const load = vi.fn().mockRejectedValueOnce(new Error("Offline")).mockResolvedValue({ ...initial, score: "1–0" });
    const { result } = renderHook(() => useLiveData(initial, load, isOngoing));
    await tick();
    expect(result.current).toEqual({ data: initial, failed: true });
    await tick();
    expect(result.current.data.score).toBe("1–0");
    expect(result.current.failed).toBe(false);
});

it("pauses while hidden and refreshes when visible again", async () => {
    const load = vi.fn().mockResolvedValue(initial);
    renderHook(() => useLiveData(initial, load, isOngoing));
    act(() => { Object.defineProperty(document, "hidden", { value: true }); document.dispatchEvent(new Event("visibilitychange")); });
    await tick();
    expect(load).not.toHaveBeenCalled();
    await act(async () => { Object.defineProperty(document, "hidden", { value: false }); document.dispatchEvent(new Event("visibilitychange")); });
    expect(load).toHaveBeenCalledTimes(1);
});

it("never overlaps requests and aborts on unmount", async () => {
    const load = vi.fn().mockImplementation(() => new Promise(() => {}));
    const { unmount } = renderHook(() => useLiveData(initial, load, isOngoing));
    await tick();
    await tick();
    expect(load).toHaveBeenCalledTimes(1);
    const signal = load.mock.calls[0][0] as AbortSignal;
    unmount();
    expect(signal.aborted).toBe(true);
});

it("discards a late response from the previous route", async () => {
    let resolve!: (value: typeof initial) => void;
    const load = vi.fn().mockImplementation(() => new Promise<typeof initial>(done => { resolve = done; }));
    const { result, rerender } = renderHook(({ data }) => useLiveData(data, load, isOngoing), { initialProps: { data: initial } });
    await tick();
    const next = { ...initial, id: 2, score: "3–0" };
    rerender({ data: next });
    await act(async () => { resolve({ ...initial, score: "9–9" }); });
    expect(result.current.data).toBe(next);
});

it("shows provider freshness, pauses and connection failures without claiming a live feed", () => {
    const synchronization = { matchId: 1, provider: "FOOTBALL_DATA" as const, paused: false, lastSuccessfulSyncAt: null, stale: true };
    const { rerender } = render(<MatchSynchronization synchronization={synchronization} />);
    expect(screen.getByRole("status")).toHaveTextContent("Data may be out of date");
    expect(screen.getByRole("status")).toHaveTextContent("No successful score synchronization yet");
    rerender(<MatchSynchronization synchronization={{ ...synchronization, paused: true, lastSuccessfulSyncAt: "2026-12-09T12:00:00Z" }} failed />);
    expect(screen.getByRole("status")).toHaveTextContent("Synchronization paused");
    expect(screen.getByRole("status")).toHaveTextContent("Showing the last available data");
    expect(screen.getByRole("status").querySelector("time")).toHaveAttribute("datetime", "2026-12-09T12:00:00Z");
    rerender(<MatchSynchronization synchronization={{ ...synchronization, stale: false }} failed />);
    expect(screen.getByRole("status")).toHaveTextContent("Data may be out of date");
});
