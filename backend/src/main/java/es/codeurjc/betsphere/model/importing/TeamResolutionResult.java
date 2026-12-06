package es.codeurjc.betsphere.model.importing;

import java.util.List;

import es.codeurjc.betsphere.model.Team;

/** Internal result containing domain entities; map it to response DTOs at the REST boundary. */
public record TeamResolutionResult(TeamResolutionStatus status, Team team, List<Team> candidates) {

    public TeamResolutionResult {
        candidates = List.copyOf(candidates);
    }
}
