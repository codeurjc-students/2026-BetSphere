import { afterEach, expect, it, vi } from "vitest";
import { getCsrfHeaders } from "../../../app/services/csrf-token";

afterEach(() => vi.unstubAllGlobals());

it("shares an in-flight CSRF token request and sends the header named by the server", async () => {
  const fetchMock = vi.fn().mockResolvedValue(
    Response.json({ headerName: "X-XSRF-TOKEN", token: "session-csrf-token" }),
  );
  vi.stubGlobal("fetch", fetchMock);

  const [first, second] = await Promise.all([getCsrfHeaders(), getCsrfHeaders()]);

  expect(fetchMock).toHaveBeenCalledExactlyOnceWith(
    "/api/v1/auth/csrf", expect.objectContaining({ credentials: "same-origin" }),
  );
  expect(first.get("X-XSRF-TOKEN")).toBe("session-csrf-token");
  expect(second.get("X-XSRF-TOKEN")).toBe("session-csrf-token");
});

it("can request a new token after a failed request", async () => {
  const fetchMock = vi.fn()
    .mockResolvedValueOnce(new Response(null, { status: 503 }))
    .mockResolvedValueOnce(Response.json({ headerName: "X-XSRF-TOKEN", token: "renewed" }));
  vi.stubGlobal("fetch", fetchMock);

  await expect(getCsrfHeaders()).rejects.toThrow("Could not verify the session request.");
  expect((await getCsrfHeaders()).get("X-XSRF-TOKEN")).toBe("renewed");
});
