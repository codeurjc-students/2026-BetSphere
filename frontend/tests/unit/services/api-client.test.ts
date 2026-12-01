import { afterEach, expect, it, vi } from "vitest";
import { apiFetch, apiJson } from "../../../app/services/api-client";
import { useAuthStore } from "../../../app/stores/auth-store";

const originalState = useAuthStore.getState();
const profileUrl = "/api/v1/users/me";
const refreshUrl = "/api/v1/auth/refresh";

afterEach(() => {
  vi.unstubAllGlobals();
  useAuthStore.setState(originalState);
});

it("retries the profile request with the renewed token after a 401", async () => {
  const profile = { username: "fan" };
  const fetchMock = vi.fn<typeof fetch>()
    .mockResolvedValueOnce(new Response(null, { status: 401 }))
    .mockResolvedValueOnce(Response.json({ status: "SUCCESS", accessToken: "renewed-token" }))
    .mockResolvedValueOnce(Response.json(profile));
  vi.stubGlobal("fetch", fetchMock);
  useAuthStore.getState().setAccessToken("expired-token");

  await expect(apiJson(profileUrl)).resolves.toEqual(profile);

  expect(fetchMock.mock.calls.map(([url]) => url)).toEqual([profileUrl, refreshUrl, profileUrl]);
  expect(new Headers(fetchMock.mock.calls[0][1]?.headers).get("Authorization")).toBe("Bearer expired-token");
  expect(new Headers(fetchMock.mock.calls[0][1]?.headers).has("X-XSRF-TOKEN")).toBe(false);
  expect(new Headers(fetchMock.mock.calls[2][1]?.headers).get("Authorization")).toBe("Bearer renewed-token");
  expect(useAuthStore.getState().accessToken).toBe("renewed-token");
});

it("clears the session and does not retry if the refresh cookie is rejected", async () => {
  const fetchMock = vi.fn<typeof fetch>()
    .mockResolvedValueOnce(Response.json({ error: "Sign in again" }, { status: 401 }))
    .mockResolvedValueOnce(Response.json({ status: "FAILURE" }, { status: 401 }));
  vi.stubGlobal("fetch", fetchMock);
  useAuthStore.getState().setSession("expired-token", {
    id: 1, username: "fan", email: "fan@example.test",
    roles: ["ROLE_REGISTERED"], birthDate: "1990-01-01", virtualBalance: 0,
  });

  await expect(apiJson(profileUrl)).rejects.toMatchObject({ status: 401, message: "Sign in again" });

  expect(fetchMock.mock.calls.map(([url]) => url)).toEqual([profileUrl, refreshUrl]);
  expect(useAuthStore.getState()).toMatchObject({ accessToken: null, user: null });
});

it.each(["POST", "PUT", "PATCH", "DELETE"])("sends CSRF and bearer headers for a %s to the API", async (method) => {
  const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(new Response(null, { status: 204 }));
  vi.stubGlobal("fetch", fetchMock);
  useAuthStore.getState().setAccessToken("access-token");

  await apiFetch("/api/v1/sports/", { method });

  const headers = new Headers(fetchMock.mock.calls[0][1]?.headers);
  expect(headers.get("X-XSRF-TOKEN")).toBe("csrf-test-token");
  expect(headers.get("Authorization")).toBe("Bearer access-token");
});

it("keeps the original request headers when adding the token", async () => {
  const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(new Response(null, { status: 204 }));
  vi.stubGlobal("fetch", fetchMock);
  const request = new Request(new URL("/api/v1/images", location.origin), {
    method: "POST",
    headers: { "Content-Type": "application/json" },
  });

  await apiFetch(request);

  const headers = new Headers(fetchMock.mock.calls[0][1]?.headers);
  expect(headers.get("Content-Type")).toBe("application/json");
  expect(headers.get("X-XSRF-TOKEN")).toBe("csrf-test-token");
});

it("keeps the CSRF token out of requests to another origin", async () => {
  const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(new Response(null, { status: 204 }));
  vi.stubGlobal("fetch", fetchMock);

  await apiFetch("https://external.example/api/write", { method: "POST", unauthenticated: true });

  expect(new Headers(fetchMock.mock.calls[0][1]?.headers).has("X-XSRF-TOKEN")).toBe(false);
});

vi.mock("../../../app/services/csrf-token", () => ({
  getCsrfHeaders: async () => new Headers({ "X-XSRF-TOKEN": "csrf-test-token" }),
}));
