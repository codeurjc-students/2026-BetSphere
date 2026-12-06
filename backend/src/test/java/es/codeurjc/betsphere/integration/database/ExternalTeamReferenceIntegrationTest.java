package es.codeurjc.betsphere.integration.database;

import static es.codeurjc.betsphere.model.SportsDataProvider.FOOTBALL_DATA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import es.codeurjc.betsphere.model.ExternalTeamReference;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.repository.ExternalTeamReferenceRepository;
import es.codeurjc.betsphere.repository.TeamRepository;
import es.codeurjc.betsphere.support.MysqlTestConfiguration;
import jakarta.persistence.EntityManager;

@SpringBootTest
@Import(MysqlTestConfiguration.class)
@Transactional
class ExternalTeamReferenceIntegrationTest {

    @Autowired private ExternalTeamReferenceRepository references;
    @Autowired private TeamRepository teams;
    @Autowired private EntityManager entityManager;

    @Test
    void providerIdentityKeepsTheSameLocalTeamAndItsCuratedDataAfterRename() {
        var team = teams.save(new Team("Imported identity QA", "Spain", "/images/curated.png"));
        team.setWins(7);
        var reference = references.saveAndFlush(new ExternalTeamReference(FOOTBALL_DATA, "81", team));
        var teamId = team.getId();
        var referenceId = reference.getId();
        team.setName("Renamed local identity QA");
        teams.flush();
        entityManager.clear();

        var loaded = references.findByProviderAndExternalId(FOOTBALL_DATA, "81").orElseThrow();

        assertThat(loaded.getId()).isEqualTo(referenceId);
        assertThat(loaded.getTeam().getId()).isEqualTo(teamId);
        assertThat(loaded.getTeam().getName()).isEqualTo("Renamed local identity QA");
        assertThat(loaded.getTeam().getCountry()).isEqualTo("Spain");
        assertThat(loaded.getTeam().getLogoUrl()).isEqualTo("/images/curated.png");
        assertThat(loaded.getTeam().getWins()).isEqualTo(7);
        assertThat(references.findByProviderAndTeamId(FOOTBALL_DATA, teamId))
                .get().extracting(ExternalTeamReference::getExternalId).isEqualTo("81");
    }

    @Test
    void storesTheFullThousandCharacterIdentityAndDistinguishesItsLastCharacter() {
        var first = teams.save(new Team("Long external identity QA", null, null));
        var second = teams.save(new Team("Different long external identity QA", null, null));
        var prefix = "1".repeat(999);
        references.saveAndFlush(new ExternalTeamReference(FOOTBALL_DATA, prefix + "1", first));
        references.saveAndFlush(new ExternalTeamReference(FOOTBALL_DATA, prefix + "2", second));
        var firstId = first.getId();
        var secondId = second.getId();
        entityManager.clear();

        assertThat(references.findByProviderAndExternalId(FOOTBALL_DATA, prefix + "1").orElseThrow()
                .getTeam().getId()).isEqualTo(firstId);
        assertThat(references.findByProviderAndExternalId(FOOTBALL_DATA, prefix + "2").orElseThrow()
                .getTeam().getId()).isEqualTo(secondId);
    }

    @Test
    void sameProviderIdentityCannotPointToTwoLocalTeams() {
        var first = teams.save(new Team("First external identity QA", null, null));
        var second = teams.save(new Team("Second external identity QA", null, null));
        references.saveAndFlush(new ExternalTeamReference(FOOTBALL_DATA, "81", first));

        assertThatThrownBy(() -> references.saveAndFlush(new ExternalTeamReference(FOOTBALL_DATA, "81", second)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void localTeamCannotHaveTwoIdentitiesWithinTheSameProvider() {
        var team = teams.save(new Team("Single provider identity QA", null, null));
        references.saveAndFlush(new ExternalTeamReference(FOOTBALL_DATA, "81", team));

        assertThatThrownBy(() -> references.saveAndFlush(new ExternalTeamReference(FOOTBALL_DATA, "82", team)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
