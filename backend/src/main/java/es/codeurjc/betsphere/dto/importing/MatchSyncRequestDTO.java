package es.codeurjc.betsphere.dto.importing;

import java.util.List;

/** Local BetSphere match IDs; provider identities and authors are resolved on the server. */
public record MatchSyncRequestDTO(List<Long> matchIds) {
}
