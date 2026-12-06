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

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.ExternalCompetitionReference;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.repository.CompetitionRepository;
import es.codeurjc.betsphere.repository.ExternalCompetitionReferenceRepository;
import es.codeurjc.betsphere.repository.SportRepository;
import es.codeurjc.betsphere.repository.TeamRepository;
import es.codeurjc.betsphere.support.MysqlTestConfiguration;
import jakarta.persistence.EntityManager;

@SpringBootTest
@Import(MysqlTestConfiguration.class)
@Transactional
class ExternalCompetitionReferenceIntegrationTest {

    @Autowired private ExternalCompetitionReferenceRepository references;
    @Autowired private CompetitionRepository competitions;
    @Autowired private SportRepository sports;
    @Autowired private TeamRepository teams;
    @Autowired private EntityManager entityManager;

    @Test
    void mappingPreservesTheLocalCompetitionAndItsExistingRelationships() {
        var competition = newCompetition("Curated league QA");
        var team = teams.save(new Team("Curated league participant QA", "Spain", "/images/team.png"));
        competition.getTeams().add(team);
        var reference = references.saveAndFlush(
                new ExternalCompetitionReference(FOOTBALL_DATA, "PD", competition));
        var referenceId = reference.getId();
        var competitionId = competition.getId();
        var teamId = team.getId();
        entityManager.clear();

        var loaded = references.findByProviderAndCompetitionCode(FOOTBALL_DATA, "PD")
                .orElseThrow();

        assertThat(loaded.getId()).isEqualTo(referenceId);
        assertThat(loaded.getCompetition().getId()).isEqualTo(competitionId);
        assertThat(loaded.getCompetition().getName()).isEqualTo("Curated league QA");
        assertThat(loaded.getCompetition().getCountry()).isEqualTo("Spain");
        assertThat(loaded.getCompetition().getIconUrl()).isEqualTo("/images/league.png");
        assertThat(loaded.getCompetition().getSport().getName()).isEqualTo("Football");
        assertThat(loaded.getCompetition().getTeams()).extracting(Team::getId).containsExactly(teamId);
        assertThat(references.findByCompetitionId(competitionId))
                .get().extracting(ExternalCompetitionReference::getId).isEqualTo(referenceId);
    }

    @Test
    void distinctProviderCompetitionsKeepSeparateLocalMappings() {
        var firstCompetition = newCompetition("First distinct league QA");
        var secondCompetition = newCompetition("Second distinct league QA");
        references.saveAndFlush(new ExternalCompetitionReference(FOOTBALL_DATA, "PD", firstCompetition));
        references.saveAndFlush(new ExternalCompetitionReference(FOOTBALL_DATA, "PL", secondCompetition));
        var firstId = firstCompetition.getId();
        var secondId = secondCompetition.getId();
        entityManager.clear();

        var first = references.findByProviderAndCompetitionCode(FOOTBALL_DATA, "PD")
                .orElseThrow();
        var second = references.findByProviderAndCompetitionCode(FOOTBALL_DATA, "PL")
                .orElseThrow();

        assertThat(first.getId()).isNotEqualTo(second.getId());
        assertThat(first.getCompetition().getId()).isEqualTo(firstId);
        assertThat(second.getCompetition().getId()).isEqualTo(secondId);
        assertThat(references.findByProviderAndCompetitionCode(FOOTBALL_DATA, "UNKNOWN")).isEmpty();
    }

    @Test
    void sameProviderCompetitionCannotPointToTwoLocalCompetitions() {
        var first = newCompetition("First mapped league QA");
        var second = newCompetition("Second mapped league QA");
        references.saveAndFlush(new ExternalCompetitionReference(FOOTBALL_DATA, "PD", first));

        assertThatThrownBy(() -> references.saveAndFlush(
                new ExternalCompetitionReference(FOOTBALL_DATA, "pd", second)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void localCompetitionCannotHaveTwoExternalReferences() {
        var competition = newCompetition("Conflicting league codes QA");
        references.saveAndFlush(new ExternalCompetitionReference(FOOTBALL_DATA, "PD", competition));

        assertThatThrownBy(() -> references.saveAndFlush(
                new ExternalCompetitionReference(FOOTBALL_DATA, "PL", competition)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Competition newCompetition(String name) {
        var football = sports.findByName("Football").orElseThrow();
        return competitions.save(new Competition(name, "Spain", football, "/images/league.png"));
    }
}
