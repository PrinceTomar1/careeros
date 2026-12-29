/**
 * Free hosting tiers (e.g. Render's) stop idle services and start them again on the next request,
 * which can take a minute or more. Pinging the backend as soon as the page loads starts that
 * wake-up while the visitor is still reading the sign-in page, instead of on their first action.
 */

/** `https://api.example.com/api` -> `https://api.example.com` (health lives outside /api). */
export function apiOrigin(apiBaseUrl: string): string {
  return apiBaseUrl.replace(/\/+$/, "").replace(/\/api$/, "");
}

/**
 * Polls `healthUrl` until it answers 2xx (true) or `timeoutMs` passes (false). A single request
 * may itself take a while: a sleeping host holds it open until the service is up.
 */
export async function waitUntilHealthy(
  healthUrl: string,
  { intervalMs = 3000, timeoutMs = 240_000, signal }: { intervalMs?: number; timeoutMs?: number; signal?: AbortSignal } = {},
): Promise<boolean> {
  const deadline = Date.now() + timeoutMs;
  while (!signal?.aborted) {
    try {
      const response = await fetch(healthUrl, { cache: "no-store", signal });
      if (response.ok) return true;
    } catch {
      // Not up yet (or the host returned an error page without CORS headers): keep trying.
    }
    if (Date.now() + intervalMs > deadline) return false;
    await new Promise((resolve) => setTimeout(resolve, intervalMs));
  }
  return false;
}
