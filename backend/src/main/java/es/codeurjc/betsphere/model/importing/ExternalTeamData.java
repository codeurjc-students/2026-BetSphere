package es.codeurjc.betsphere.model.importing;

import es.codeurjc.betsphere.model.ExternalTeamReference;

/** Provider-neutral team data consumed by the import service, not a REST request DTO. */
public record ExternalTeamData(String externalId, String name, String shortName, String country) {

    public ExternalTeamData {
        externalId = ExternalTeamReference.normalizeExternalId(externalId);
        if (name == null || name.isBlank() || name.length() > 255) {
            throw new IllegalArgumentException("Provider team name must contain between 1 and 255 characters.");
        }
        name = name.strip();
        shortName = shortName == null ? null : shortName.strip();
        if (country != null && country.length() > 255) {
            throw new IllegalArgumentException("Provider team country cannot exceed 255 characters.");
        }
    }
}
