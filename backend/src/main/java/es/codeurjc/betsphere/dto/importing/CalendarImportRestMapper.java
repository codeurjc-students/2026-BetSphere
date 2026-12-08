package es.codeurjc.betsphere.dto.importing;

import org.springframework.stereotype.Component;

import es.codeurjc.betsphere.model.importing.CalendarImportIssue;
import es.codeurjc.betsphere.model.importing.CalendarImportResult;
import es.codeurjc.betsphere.model.importing.CompetitionMappingResult;
import es.codeurjc.betsphere.model.importing.TeamResolutionResult;
import es.codeurjc.betsphere.model.importing.MappingResetPreview;
import es.codeurjc.betsphere.model.importing.MatchSyncResult;
import es.codeurjc.betsphere.model.importing.MatchSyncControl;

@Component
public class CalendarImportRestMapper {

    public MatchSyncControlDTO toDTO(MatchSyncControl control) {
        return new MatchSyncControlDTO(control.matchId(), control.paused(), control.lastSuccessfulSyncAt(), control.provider(), control.stale());
    }

    public MatchSyncResultDTO toDTO(MatchSyncResult result) {
        return new MatchSyncResultDTO(result.matchId(), result.outcome().name());
    }

    public MappingResetPreviewDTO toDTO(MappingResetPreview preview) {
        return new MappingResetPreviewDTO(preview.competitionId(), preview.competitionName(), preview.provider().name(),
                preview.competitionCode(), preview.confirmationToken(), preview.importedMatchIds(), preview.detachableTeams());
    }

    public CompetitionMappingDTO toDTO(CompetitionMappingResult mapping) {
        return new CompetitionMappingDTO(mapping.competitionId(), mapping.provider().name(), mapping.competitionCode());
    }

    public CalendarImportResultDTO toDTO(CalendarImportResult result) {
        return new CalendarImportResultDTO(result.competitionId(), result.season(), result.created(), result.updated(),
                result.unchanged(), result.pending().stream().map(this::toDTO).toList());
    }

    private CalendarImportIssueDTO toDTO(CalendarImportIssue issue) {
        return new CalendarImportIssueDTO(issue.externalMatchId(), issue.reason().name(), issue.teams().stream()
                .map(team -> new TeamImportReviewDTO(team.externalTeamId(), team.name(), team.candidateTeamIds())).toList());
    }

    public TeamImportLinkDTO toDTO(TeamResolutionResult result) {
        return new TeamImportLinkDTO(result.team().getId(), result.status().name());
    }
}
