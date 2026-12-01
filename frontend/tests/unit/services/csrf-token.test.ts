import { afterEach, beforeEach, expect, it, vi } from "vitest";

vi.unmock("../../../app/services/csrf-token");

beforeEach(() => vi.resetModules());
afterEach(() => vi.unstubAllGlobals());

it("shares an in-flight token request and reuses the result on later writes", async () => {
  const { getCsrfHeaders } = await import("../../../app/services/csrf-token");
  const fetchMock = vi.fn().mockResolvedValue(
    Response.json({ headerName: "X-XSRF-TOKEN", token: "session-csrf-token" }),
  );
  vi.stubGlobal("fetch", fetchMock);

  const [first, second] = await Promise.all([getCsrfHeaders(), getCsrfHeaders()]);
  const later = await getCsrfHeaders();

  expect(fetchMock).toHaveBeenCalledExactlyOnceWith(
    "/api/v1/auth/csrf", expect.objectContaining({ credentials: "same-origin" }),
  );
  expect(first.get("X-XSRF-TOKEN")).toBe("session-csrf-token");
  expect(second.get("X-XSRF-TOKEN")).toBe("session-csrf-token");
  expect(later.get("X-XSRF-TOKEN")).toBe("session-csrf-token");
});

it("can request a new token after a failed request", async () => {
  const { getCsrfHeaders } = await import("../../../app/services/csrf-token");
  const fetchMock = vi.fn()
    .mockResolvedValueOnce(new Response(null, { status: 503 }))
    .mockResolvedValueOnce(Response.json({ headerName: "X-XSRF-TOKEN", token: "renewed" }));
  vi.stubGlobal("fetch", fetchMock);

  await expect(getCsrfHeaders()).rejects.toThrow("Could not verify the session request.");
  expect((await getCsrfHeaders()).get("X-XSRF-TOKEN")).toBe("renewed");
});

it("retrieves a fresh token and retries once after a CSRF rejection", async () => {
  const { fetchWithCsrf } = await import("../../../app/services/csrf-request");
  const fetchMock = vi.fn<typeof fetch>()
    .mockResolvedValueOnce(Response.json({ headerName: "X-XSRF-TOKEN", token: "expired" }))
    .mockResolvedValueOnce(new Response(null, { status: 403, headers: { "X-CSRF-Error": "invalid-token" } }))
    .mockResolvedValueOnce(Response.json({ headerName: "X-XSRF-TOKEN", token: "renewed" }))
    .mockResolvedValueOnce(new Response(null, { status: 204 }))
    .mockResolvedValueOnce(new Response(null, { status: 204 }));
  vi.stubGlobal("fetch", fetchMock);
  const url = "/api/v1/sports/1";

  expect((await fetchWithCsrf(url, { method: "DELETE" })).status).toBe(204);
  expect((await fetchWithCsrf(url, { method: "DELETE" })).status).toBe(204);

  expect(fetchMock.mock.calls.map(([input]) => input)).toEqual([
    "/api/v1/auth/csrf", url, "/api/v1/auth/csrf", url, url,
  ]);
  expect(new Headers(fetchMock.mock.calls[1][1]?.headers).get("X-XSRF-TOKEN")).toBe("expired");
  expect(new Headers(fetchMock.mock.calls[3][1]?.headers).get("X-XSRF-TOKEN")).toBe("renewed");
  expect(new Headers(fetchMock.mock.calls[4][1]?.headers).get("X-XSRF-TOKEN")).toBe("renewed");
});

it("does not retry a 403 caused by permissions", async () => {
  const { fetchWithCsrf } = await import("../../../app/services/csrf-request");
  const fetchMock = vi.fn<typeof fetch>()
    .mockResolvedValueOnce(Response.json({ headerName: "X-XSRF-TOKEN", token: "valid" }))
    .mockResolvedValueOnce(new Response(null, { status: 403 }));
  vi.stubGlobal("fetch", fetchMock);

  expect((await fetchWithCsrf("/api/v1/sports/1", { method: "DELETE" })).status).toBe(403);
  expect(fetchMock).toHaveBeenCalledTimes(2);
});
