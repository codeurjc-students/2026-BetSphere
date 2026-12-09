import { useEffect, useRef, useState } from "react";

export const LIVE_REFRESH_MS = 30_000;
export const isOngoing = (match: { gameStatus: string }) => !["FINISHED", "CANCELLED"].includes(match.gameStatus);

/** Refresh local API data without replacing the last good response on failure. */
export function useLiveData<T>(initial: T, load: (signal: AbortSignal) => Promise<T>, shouldRefresh: (value: T) => boolean) {
    const [snapshot, setSnapshot] = useState({ source: initial, data: initial, failed: false });
    const current = snapshot.source === initial ? snapshot : { source: initial, data: initial, failed: false };
    const enabled = shouldRefresh(current.data);
    const loader = useRef(load);
    useEffect(() => { loader.current = load; }, [load]);
    useEffect(() => {
        if (!enabled) return;
        let disposed = false;
        let timer: ReturnType<typeof setTimeout> | undefined;
        let request: AbortController | undefined;
        async function refresh() {
            if (disposed || document.hidden || request) return;
            const controller = new AbortController();
            request = controller;
            try {
                const data = await loader.current(AbortSignal.any([controller.signal, AbortSignal.timeout(10_000)]));
                if (!disposed && !controller.signal.aborted) setSnapshot({ source: initial, data, failed: false });
            } catch {
                if (!disposed && !controller.signal.aborted) setSnapshot(previous => ({
                    source: initial, data: previous.source === initial ? previous.data : initial, failed: true,
                }));
            } finally {
                if (request === controller) request = undefined;
                if (!disposed && !document.hidden) timer = setTimeout(refresh, LIVE_REFRESH_MS);
            }
        }
        function visibilityChanged() {
            clearTimeout(timer);
            if (document.hidden) request?.abort();
            else void refresh();
        }
        if (!document.hidden) timer = setTimeout(refresh, LIVE_REFRESH_MS);
        document.addEventListener("visibilitychange", visibilityChanged);
        return () => {
            disposed = true;
            clearTimeout(timer);
            request?.abort();
            document.removeEventListener("visibilitychange", visibilityChanged);
        };
    }, [initial, enabled]);
    return { data: current.data, failed: current.failed };
}
