package es.codeurjc.betsphere.model.importing;

import java.util.List;

public record TeamImportReview(String externalTeamId, String name, List<Long> candidateTeamIds) {
    public TeamImportReview {
        candidateTeamIds = List.copyOf(candidateTeamIds);
    }
}
