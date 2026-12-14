import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { createMemoryRouter, RouterProvider, useLoaderData } from "react-router";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import HistoryPage, { clientLoader } from "../../../app/routes/history";
import ProfilePage, { clientLoader as profileLoader } from "../../../app/routes/profile";
import { getWalletBalance, getWalletMovements } from "../../../app/services/wallet-service";
import { useAuthStore } from "../../../app/stores/auth-store";
import type { WalletMovementDTO } from "../../../app/dtos/WalletDTO";

vi.mock("../../../app/services/wallet-service", async importOriginal => ({
  ...await importOriginal<typeof import("../../../app/services/wallet-service")>(),
  getWalletBalance: vi.fn(), getWalletMovements: vi.fn(),
}));
const user = { id: 1, username: "fan", email: "fan@test.example", roles: ["ROLE_REGISTERED"], virtualBalance: 42.5 };
const initialState = useAuthStore.getState();
const movement: WalletMovementDTO = { id: 7, type: "DEPOSIT", amount: 100, reference: "deposit:7",
  createdAt: "2026-12-14T10:00:00Z", reversedMovementId: null };
const page = (content = [movement], number = 0, last = true) => ({
  content, number, size: 10, totalElements: last ? content.length : 11, totalPages: last ? 1 : 2, last,
});
const routers: ReturnType<typeof createMemoryRouter>[] = [];

beforeEach(() => {
  vi.resetAllMocks();
  useAuthStore.getState().setSession("test-token", user);
  vi.mocked(getWalletBalance).mockResolvedValue({ balance: 90 });
  vi.mocked(getWalletMovements).mockResolvedValue(page());
});
afterEach(() => {
  routers.splice(0).forEach(router => router.dispose());
  useAuthStore.setState(initialState);
});
function renderPage(url = "/history") {
  const router = createMemoryRouter([
    { path: "/history", loader: clientLoader, Component: () => <HistoryPage loaderData={useLoaderData()} /> },
    { path: "/profile", loader: profileLoader, Component: () => <ProfilePage loaderData={useLoaderData()} /> },
    { path: "/login", Component: () => <h1>Sign in</h1> },
  ], { initialEntries: [url] });
  routers.push(router); render(<RouterProvider router={router} />); return router;
}

it("reads the current profile balance and opens the wallet without displaying a cached balance", async () => {
  renderPage("/profile");
  expect(await screen.findByText("€90.00")).toBeInTheDocument();
  expect(screen.queryByText("€42.50")).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole("link", { name: "View my history" }));
  expect(await screen.findByRole("heading", { name: "Wallet movements" })).toBeInTheDocument();
  expect(screen.getByText("Deposit")).toBeInTheDocument();
  expect(screen.getByText("+€100.00")).toBeInTheDocument();
  expect(screen.getByText("Reference: deposit:7")).toBeInTheDocument();
  expect(screen.getByRole("link", { name: "Explore matches" })).toHaveAttribute("href", "/matches");
});

it("distinguishes debits and reversals and preserves page URLs and browser history", async () => {
  vi.mocked(getWalletMovements).mockImplementation(async number => number === 0 ? page([
    { ...movement, type: "REVERSAL", reversedMovementId: 5 },
    { ...movement, id: 6, type: "BET_STAKE", amount: -10, reference: "bet:6" },
  ], 0, false) : page([{ ...movement, id: 3, type: "OPENING", amount: 0 }], 1));
  const router = renderPage("/history?context=account");
  expect(await screen.findByText("Reverses movement #5")).toBeInTheDocument();
  expect(screen.getByText("-€10.00")).toBeInTheDocument();
  fireEvent.click(screen.getByRole("link", { name: "Older movements" }));
  expect(await screen.findByText("Opening balance")).toBeInTheDocument();
  expect(router.state.location.search).toContain("context=account");
  expect(router.state.location.search).toContain("walletPage=1");
  await act(async () => { await router.navigate(-1); });
  expect(screen.getByText("Bet stake")).toBeInTheDocument();
  expect(getWalletMovements).toHaveBeenLastCalledWith(0, expect.any(AbortSignal));
});

it("shows an empty wallet and recovers from independent balance and history failures", async () => {
  vi.mocked(getWalletBalance).mockRejectedValueOnce(new Error("Offline"));
  vi.mocked(getWalletMovements).mockResolvedValueOnce(page([]));
  renderPage();
  expect(await screen.findByRole("alert")).toHaveTextContent("Could not load your balance.");
  expect(screen.getByText("No wallet movements yet")).toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Retry wallet" }));
  expect(await screen.findByText("€90.00")).toBeInTheDocument();
  expect(await screen.findByText("Deposit")).toBeInTheDocument();
  vi.mocked(getWalletMovements).mockRejectedValueOnce(new Error("Unavailable"));
  fireEvent.click(screen.getByRole("button", { name: "Refresh wallet" }));
  expect(await screen.findByRole("alert")).toHaveTextContent("Could not load your movements.");
  expect(screen.getByText("€90.00")).toBeInTheDocument();
});

it("retries a profile balance failure without replacing it with the stored balance", async () => {
  vi.mocked(getWalletBalance).mockRejectedValueOnce(new Error("Offline"));
  renderPage("/profile");
  expect(await screen.findByRole("alert")).toHaveTextContent("Could not load your balance.");
  expect(screen.queryByText("€42.50")).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Retry balance" }));
  expect(await screen.findByText("€90.00")).toBeInTheDocument();
});

it("requires a session before requesting private wallet data", async () => {
  useAuthStore.getState().clearSession();
  const router = renderPage("/history?walletPage=1");
  expect(await screen.findByRole("heading", { name: "Sign in" })).toBeInTheDocument();
  expect(router.state.location.search).toContain("returnTo=%2Fhistory%3FwalletPage%3D1");
  expect(getWalletBalance).not.toHaveBeenCalled();
  expect(getWalletMovements).not.toHaveBeenCalled();
});

it("loads the requested page after a direct navigation and does not restore an aborted response", async () => {
  let release!: () => void;
  vi.mocked(getWalletMovements).mockImplementationOnce(() => new Promise(resolve => {
    release = () => resolve(page([{ ...movement, reference: "old-request" }]));
  })).mockResolvedValue(page([{ ...movement, reference: "new-request" }], 1));
  const router = renderPage();
  await waitFor(() => expect(getWalletMovements).toHaveBeenCalled());
  await act(async () => { await router.navigate("/history?walletPage=1"); });
  expect(screen.getByText("Reference: new-request")).toBeInTheDocument();
  await act(async () => { release(); });
  expect(screen.queryByText("Reference: old-request")).not.toBeInTheDocument();
});
