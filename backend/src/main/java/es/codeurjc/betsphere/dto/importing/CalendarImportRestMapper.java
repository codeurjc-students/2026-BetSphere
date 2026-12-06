package es.codeurjc.betsphere.dto.importing;

import org.springframework.stereotype.Component;

import es.codeurjc.betsphere.model.importing.CalendarImportIssue;
import es.codeurjc.betsphere.model.importing.CalendarImportResult;
import es.codeurjc.betsphere.model.importing.CompetitionMappingResult;
import es.codeurjc.betsphere.model.importing.TeamResolutionResult;

@Component
public class CalendarImportRestMapper {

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
