import { afterEach, expect, it, vi } from "vitest";
import { getWalletBalance, getWalletMovements } from "../../../app/services/wallet-service";
import { useAuthStore } from "../../../app/stores/auth-store";

const initialState = useAuthStore.getState();
afterEach(() => { vi.unstubAllGlobals(); useAuthStore.setState(initialState); });

it("requests only the authenticated wallet and forwards pagination and cancellation", async () => {
  useAuthStore.setState({ accessToken: "wallet-token", initialized: true });
  const fetchMock = vi.fn().mockImplementation(async () => Response.json({ balance: 12.35 }));
  vi.stubGlobal("fetch", fetchMock);
  const signal = new AbortController().signal;
  await expect(getWalletBalance(signal)).resolves.toEqual({ balance: 12.35 });
  expect(fetchMock).toHaveBeenLastCalledWith("/api/v1/wallets/me", expect.objectContaining({ signal }));
  expect(fetchMock.mock.calls[0][1].headers.get("Authorization")).toBe("Bearer wallet-token");
  await getWalletMovements(2, signal);
  expect(fetchMock).toHaveBeenLastCalledWith("/api/v1/wallets/me/movements?page=2&size=10", expect.objectContaining({ signal }));
});
