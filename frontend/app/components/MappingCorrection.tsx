import { useState } from "react";
import type { FetcherWithComponents } from "react-router";
import type { MappingResetPreviewDTO } from "../dtos/CalendarImportDTO";
import { ImportFeedback } from "./ImportReport";

export type MappingCorrectionData = { ok: boolean; message: string; resetPreview?: MappingResetPreviewDTO; resetCompetitionId?: number };

export default function MappingCorrection({ competitionId, busy, fetcher }: {
    competitionId: number; busy: boolean; fetcher: FetcherWithComponents<MappingCorrectionData>;
}) {
    const [open, setOpen] = useState(false);
    const preview = fetcher.state === "idle" && fetcher.data?.resetPreview?.competitionId === competitionId
        ? fetcher.data.resetPreview : undefined;
    return <div className="mapping-correction">
        <button className="btn btn-outline-light mt-3" type="button" disabled={busy} aria-expanded={open} aria-controls="mapping-correction-panel" onClick={() => {
            setOpen(true);
            fetcher.submit({ intent: "reset-preview", competitionId }, { method: "post" });
        }}>{open ? "Refresh cleanup preview" : "Correct connection"}</button>
        {open && <section id="mapping-correction-panel" className="mapping-correction-panel" aria-labelledby="mapping-correction-title" aria-busy={busy}>
            <div className="d-flex align-items-start justify-content-between gap-2"><h3 id="mapping-correction-title">Review connection cleanup</h3><button className="btn btn-outline-light btn-sm" type="button" disabled={busy} onClick={() => setOpen(false)}>Cancel</button></div>
            {fetcher.state !== "idle" && <p role="status">{fetcher.formData?.get("intent") === "reset" ? "Cleaning up the connection…" : "Loading cleanup preview…"}</p>}
            {fetcher.state === "idle" && fetcher.data?.ok === false && <ImportFeedback data={fetcher.data} />}
            {preview && <fetcher.Form method="post" key={preview.confirmationToken}>
                <input type="hidden" name="intent" value="reset" /><input type="hidden" name="competitionId" value={competitionId} />
                <input type="hidden" name="confirmationToken" value={preview.confirmationToken} />
                <p><strong>{preview.competitionName}</strong> is connected to <strong>{preview.competitionCode}</strong>.</p>
                <p>{preview.importedMatchIds.length === 0 ? "No imported matches will be deleted. This removes the connection so you can choose the correct code." : <><strong>{preview.importedMatchIds.length} imported matches will be permanently deleted</strong>, across all imported seasons and including any edits made to them. Manually created matches and the competition itself are preserved.</>}</p>
                {preview.importedMatchIds.length > 0 && <details><summary>Match IDs to delete ({preview.importedMatchIds.length})</summary><p className="mapping-reset-ids">{preview.importedMatchIds.join(", ")}</p></details>}
                {Object.keys(preview.detachableTeams).length > 0 && <fieldset className="mapping-detach-teams" disabled={busy}>
                    <legend>Optional team memberships to remove</legend><p className="muted small">Leave unchecked to keep them in this competition. Teams remain in the catalogue and in other competitions. Teams needed by retained matches cannot be selected.</p>
                    {Object.entries(preview.detachableTeams).map(([id, name]) => <div className="form-check" key={id}><input className="form-check-input" type="checkbox" id={`detach-team-${id}`} name="detachTeamId" value={id} /><label className="form-check-label" htmlFor={`detach-team-${id}`}>{name} · #{id}</label></div>)}
                </fieldset>}
                <label className="form-label mt-3" htmlFor="mapping-confirm-code">Type {preview.competitionCode} to confirm</label>
                <input className="form-control" id="mapping-confirm-code" name="confirmedCode" required pattern={preview.competitionCode} autoComplete="off" disabled={busy} />
                <button className="btn btn-outline-danger w-100 mt-3" type="submit" disabled={busy}>Clean up and disconnect</button>
                <p className="muted small mt-2 mb-0">After cleanup, connect the correct league code. This operation does not contact the provider.</p>
            </fetcher.Form>}
        </section>}
    </div>;
}
