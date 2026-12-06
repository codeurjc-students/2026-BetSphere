package es.codeurjc.betsphere.model.importing;

import java.util.List;

/** Completed transaction summary. A repeated calendar can contain only unchanged fixtures. */
public record CalendarImportResult(Long competitionId, int season, int created, int updated, int unchanged,
        List<CalendarImportIssue> pending) {
    public CalendarImportResult {
        pending = List.copyOf(pending);
    }
}
