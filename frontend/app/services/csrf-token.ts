let tokenRequest: Promise<{ headerName: string; token: string }> | undefined;
const requestedTokens = new WeakMap<Headers, NonNullable<typeof tokenRequest>>();

async function requestCsrfToken(): Promise<{ headerName: string; token: string }> {
  const response = await fetch("/api/v1/auth/csrf", {
    credentials: "same-origin",
    signal: AbortSignal.timeout(8_000),
  });
  if (!response.ok) throw new Error("Could not verify the session request.");
  return response.json();
}

export async function getCsrfHeaders(): Promise<Headers> {
  const request = tokenRequest ??= requestCsrfToken();
  try {
    const { headerName, token } = await request;
    const headers = new Headers({ [headerName]: token });
    requestedTokens.set(headers, request);
    return headers;
  } catch (error) {
    if (tokenRequest === request) tokenRequest = undefined;
    throw error;
  }
}

export function invalidateCsrfToken(headers: Headers): void {
  if (requestedTokens.get(headers) === tokenRequest) tokenRequest = undefined;
}
