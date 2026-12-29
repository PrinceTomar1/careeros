import { useEffect, useState } from "react";
import { API_BASE_URL } from "../api/client";
import { apiOrigin, waitUntilHealthy } from "../lib/serverWarmup";

type State = "checking" | "waking" | "ready" | "unreachable";

/** How long the API may take before we tell the visitor it's starting up. */
const SLOW_AFTER_MS = 2500;

/**
 * Wakes the backend as soon as the app loads and explains the delay if it was asleep, so a slow
 * first request on a free host reads as "starting up", not "broken".
 */
export function ServerWakeBanner() {
  const [state, setState] = useState<State>("checking");

  useEffect(() => {
    const controller = new AbortController();
    const slowTimer = setTimeout(() => setState((s) => (s === "checking" ? "waking" : s)), SLOW_AFTER_MS);
    waitUntilHealthy(`${apiOrigin(API_BASE_URL)}/actuator/health`, { signal: controller.signal }).then((healthy) => {
      if (!controller.signal.aborted) setState(healthy ? "ready" : "unreachable");
    });
    return () => {
      controller.abort();
      clearTimeout(slowTimer);
    };
  }, []);

  if (state === "waking") {
    return (
      <div
        role="status"
        className="fixed inset-x-0 top-0 z-50 flex items-center justify-center gap-3 border-b border-amber-300 bg-amber-50/95 px-4 py-2 text-sm text-amber-900 backdrop-blur"
      >
        <span className="h-3 w-3 animate-spin rounded-full border-2 border-amber-300 border-t-amber-700" />
        <span>
          Starting the server. CareerOS runs on a free host that sleeps when idle, so the first request can take
          about a minute.
        </span>
      </div>
    );
  }

  if (state === "unreachable") {
    return (
      <div
        role="alert"
        className="fixed inset-x-0 top-0 z-50 border-b border-red-300 bg-red-50/95 px-4 py-2 text-center text-sm text-red-900"
      >
        The server isn&apos;t responding right now. Please refresh in a minute.
      </div>
    );
  }

  return null;
}
