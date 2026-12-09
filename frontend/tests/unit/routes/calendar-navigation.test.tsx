import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { createMemoryRouter, RouterProvider, useLoaderData, MemoryRouter } from "react-router";
import { afterEach, expect, it, vi } from "vitest";
import MatchList, { clientLoader } from "../../../app/routes/matches";
import Header from "../../../app/components/Header";
import MatchCalendar from "../../../app/components/MatchCalendar";
import { todayDate, moveDate, validCalendarDate } from "../../../app/services/match-calendar";
import { useAuthStore } from "../../../app/stores/auth-store";

const routers: ReturnType<typeof createMemoryRouter>[] = [];
const auth = useAuthStore.getState();
afterEach(() => { routers.splice(0).forEach(router => router.dispose()); vi.unstubAllGlobals(); useAuthStore.setState(auth); });
function renderCalendar(entry = "/matches") {
    const fetch = vi.fn().mockImplementation(async () => Response.json({ content: [], number: 0, size: 10, totalElements: 0, totalPages: 0, last: true }));
    vi.stubGlobal("fetch", fetch);
    const router = createMemoryRouter([{ path: "/matches", loader: clientLoader,
        Component: () => <MatchList loaderData={useLoaderData() as Awaited<ReturnType<typeof clientLoader>>} /> }], { initialEntries: [entry] });
    routers.push(router);
    render(<RouterProvider router={router} />);
    return { router, fetch };
}
it("opens today and sends the calendar date to the server before pagination", async () => {
    const { fetch } = renderCalendar();
    expect(await screen.findByRole("button", { name: todayDate(), pressed: true })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Finished" })).not.toBeInTheDocument();
    const params = new URL(String(fetch.mock.calls[0][0]), "http://localhost").searchParams;
    expect(params.get("date")).toBe(todayDate());
    expect(params.getAll("sort")).toEqual(["matchDate,asc", "id,asc"]);
});
it("navigates days, supports browser back and retains the team search", async () => {
    const { router, fetch } = renderCalendar("/matches?date=2040-02-29&q=Chelsea");
    fireEvent.click(await screen.findByRole("button", { name: "Next day" }));
    await waitFor(() => expect(router.state.location.search).toContain("date=2040-03-01"));
    expect(screen.getByRole("searchbox")).toHaveValue("Chelsea");
    await act(async () => { await router.navigate(-1); });
    expect(await screen.findByRole("button", { name: "2040-02-29", pressed: true })).toBeInTheDocument();
    expect(fetch.mock.calls.some(([url]) => String(url).includes("date=2040-03-01"))).toBe(true);
});
it("switches to all dates and restores status filters without sending a date", async () => {
    const { router, fetch } = renderCalendar("/matches?date=2040-02-29&q=Chelsea");
    fireEvent.click(await screen.findByRole("button", { name: "All dates" }));
    expect(await screen.findByRole("button", { name: "Finished" })).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Finished" }));
    await waitFor(() => expect(router.state.location.search).toContain("status=finished"));
    const params = new URL(String(fetch.mock.calls.at(-1)![0]), "http://localhost").searchParams;
    expect(params.get("date")).toBeNull();
    expect(params.get("q")).toBe("Chelsea");
    expect(params.get("status")).toBe("FINISHED");
});
it("rejects invalid URLs instead of querying an unfiltered schedule", async () => {
    await expect(clientLoader({ request: new Request("http://localhost/matches?date=2040-02-30") } as never)).rejects.toMatchObject({ status: 400 });
    expect(validCalendarDate("2040-02-29")).toBe(true);
    expect(validCalendarDate("2039-02-29")).toBe(false);
    expect(moveDate("2040-02-29", 1)).toBe("2040-03-01");
    expect(moveDate("2040-01-01", -1)).toBe("2039-12-31");
});
it("lets the user jump directly to a distant date", () => {
    const change = vi.fn();
    render(<MatchCalendar date="2040-02-29" onChange={change} />);
    fireEvent.change(screen.getByLabelText("Jump to date"), { target: { value: "2041-07-12" } });
    expect(change).toHaveBeenCalledWith("2041-07-12");
});
it("exposes descriptive administration shortcuts only to administrators", async () => {
    const { rerender } = render(<MemoryRouter><Header /></MemoryRouter>);
    expect(screen.queryByRole("button", { name: "Administration" })).not.toBeInTheDocument();
    act(() => { useAuthStore.getState().setUser({ id: 1, username: "admin", email: "admin@example.test", birthDate: "1990-01-01", virtualBalance: 0, roles: ["ROLE_ADMIN"] }); });
    rerender(<MemoryRouter><Header /></MemoryRouter>);
    fireEvent.click(screen.getByRole("button", { name: "Administration" }));
    expect(await screen.findByRole("link", { name: /Scores & synchronization/ })).toHaveAttribute("href", "/admin/matches");
    expect(screen.getByRole("link", { name: /Calendar imports/ })).toHaveAttribute("href", "/admin/imports");
    expect(screen.getByRole("link", { name: /Catalog & users/ })).toHaveAttribute("href", "/admin");
});
