import { getCsrfHeaders, invalidateCsrfToken } from "./csrf-token";

function send(input: RequestInfo | URL, init: RequestInit, tokenHeaders: Headers) {
  const headers = new Headers(init.headers ?? (input instanceof Request ? input.headers : undefined));
  tokenHeaders.forEach((value, name) => headers.set(name, value));
  return fetch(input, { ...init, headers });
}

export async function fetchWithCsrf(input: RequestInfo | URL, init: RequestInit): Promise<Response> {
  const retryInput = input instanceof Request ? input.clone() : input;
  const tokenHeaders = await getCsrfHeaders();
  const response = await send(input, init, tokenHeaders);
  if (response.status !== 403 || response.headers.get("X-CSRF-Error") !== "invalid-token") {
    return response;
  }

  // Spring rejected the request before invoking the controller.
  invalidateCsrfToken(tokenHeaders);
  const retryHeaders = await getCsrfHeaders();
  const retried = await send(retryInput, init, retryHeaders);
  if (retried.status === 403 && retried.headers.get("X-CSRF-Error") === "invalid-token") {
    invalidateCsrfToken(retryHeaders);
  }
  return retried;
}
