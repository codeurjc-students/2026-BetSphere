package es.codeurjc.betsphere.model.importing;

import java.time.Instant;

/** Import input, independent of the provider JSON and of JPA entities. Nullable scores are unknown. */
public record ExternalMatchData(
        Long externalId,
        String competitionCode,
        int season,
        Instant kickoff,
        ExternalMatchStatus status,
        ExternalTeamData homeTeam,
        ExternalTeamData awayTeam,
        Integer homeScore,
        Integer awayScore) {
}
