import type { MatchSyncDTO } from "../dtos/MatchSyncDTO";
import { formatDateTime } from "../services/format-date";

export default function MatchSynchronization({ synchronization, failed = false }: { synchronization?: MatchSyncDTO | null; failed?: boolean }) {
    if (!synchronization && !failed) return null;
    return <div className="match-synchronization small" role="status">
        {synchronization && <>
            <strong>Football-Data</strong> · {synchronization.paused ? "Synchronization paused" : (synchronization.stale || failed) ? "Data may be out of date" : "Data up to date"}
            <span className="d-block muted">{synchronization.lastSuccessfulSyncAt
                ? <>Last synchronized <time dateTime={synchronization.lastSuccessfulSyncAt}>{formatDateTime(synchronization.lastSuccessfulSyncAt)}</time></>
                : "No successful score synchronization yet."}</span>
        </>}
        {failed && <span className="d-block text-warning">Could not refresh. Showing the last available data; retrying automatically.</span>}
    </div>;
}
