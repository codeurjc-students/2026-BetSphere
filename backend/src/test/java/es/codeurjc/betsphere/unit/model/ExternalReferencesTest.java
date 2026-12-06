package es.codeurjc.betsphere.unit.model;

import static es.codeurjc.betsphere.model.SportsDataProvider.FOOTBALL_DATA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.ExternalCompetitionReference;
import es.codeurjc.betsphere.model.ExternalMatchReference;
import es.codeurjc.betsphere.model.ExternalTeamReference;
import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.Team;

class ExternalReferencesTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {-1L, 0L})
    void rejectsMissingOrNonPositiveMatchIdentities(Long externalId) {
        assertThatThrownBy(() -> new ExternalMatchReference(FOOTBALL_DATA, externalId, new Match()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void preservesTheNumericProviderIdentityAndRequiresItsLocalMatch() {
        var match = new Match();
        var reference = new ExternalMatchReference(FOOTBALL_DATA, 564770L, match);

        assertThat(reference.getProvider()).isEqualTo(FOOTBALL_DATA);
        assertThat(reference.getExternalId()).isEqualTo(564770L);
        assertThat(reference.getMatch()).isSameAs(match);
        assertThatThrownBy(() -> new ExternalMatchReference(null, 564770L, match))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ExternalMatchReference(FOOTBALL_DATA, 564770L, null))
                .isInstanceOf(NullPointerException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t", "8 1", "équipe", "81\n82"})
    void rejectsMissingOrNonAsciiTeamIdentities(String externalId) {
        assertThatThrownBy(() -> new ExternalTeamReference(FOOTBALL_DATA, externalId, new Team()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void acceptsAThousandCharacterTeamIdentityButRejectsLongerValues() {
        var externalId = "1".repeat(1000);
        assertThat(new ExternalTeamReference(FOOTBALL_DATA, externalId, new Team()).getExternalId())
                .isEqualTo(externalId);
        assertThatThrownBy(() -> new ExternalTeamReference(FOOTBALL_DATA, externalId + "1", new Team()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t", "P D", "LÍGA", "PD\nPL"})
    void rejectsMissingOrNonAsciiCompetitionCodes(String code) {
        assertThatThrownBy(() -> new ExternalCompetitionReference(FOOTBALL_DATA, code, new Competition()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsCompetitionCodesBeyondTheColumnLimit() {
        assertThatThrownBy(() -> new ExternalCompetitionReference(
                FOOTBALL_DATA, "P".repeat(101), new Competition()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void stripsSurroundingWhitespaceAndNormalizesCompetitionCodes() {
        var team = new Team();
        var competition = new Competition();
        var teamReference = new ExternalTeamReference(FOOTBALL_DATA, " 81 ", team);
        var competitionReference = new ExternalCompetitionReference(FOOTBALL_DATA, " pd ", competition);

        assertThat(teamReference.getExternalId()).isEqualTo("81");
        assertThat(teamReference.getTeam()).isSameAs(team);
        assertThat(competitionReference.getCompetitionCode()).isEqualTo("PD");
        assertThat(competitionReference.getCompetition()).isSameAs(competition);
    }

    @Test
    void requiresAProviderAndALocalResource() {
        assertThatThrownBy(() -> new ExternalTeamReference(null, "81", new Team()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ExternalTeamReference(FOOTBALL_DATA, "81", null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ExternalCompetitionReference(null, "PD", new Competition()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ExternalCompetitionReference(FOOTBALL_DATA, "PD", null))
                .isInstanceOf(NullPointerException.class);
    }
}
