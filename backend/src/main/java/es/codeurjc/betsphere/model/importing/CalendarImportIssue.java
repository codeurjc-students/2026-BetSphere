package es.codeurjc.betsphere.model.importing;

import java.util.List;

public record CalendarImportIssue(Long externalMatchId, CalendarImportIssueReason reason,
        List<TeamImportReview> teams) {
    public CalendarImportIssue {
        teams = List.copyOf(teams);
    }
}
