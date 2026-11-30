let tokenRequest: Promise<{ headerName: string; token: string }> | undefined;

async function requestCsrfToken(): Promise<{ headerName: string; token: string }> {
  const response = await fetch("/api/v1/auth/csrf", {
    credentials: "same-origin",
    signal: AbortSignal.timeout(8_000),
  });
  if (!response.ok) throw new Error("Could not verify the session request.");
  return response.json();
}

export async function getCsrfHeaders(): Promise<Headers> {
  tokenRequest ??= requestCsrfToken().finally(() => { tokenRequest = undefined; });
  const { headerName, token } = await tokenRequest;
  return new Headers({ [headerName]: token });
}
