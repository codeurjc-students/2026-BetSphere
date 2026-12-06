package es.codeurjc.betsphere.integration.database;

import static es.codeurjc.betsphere.model.SportsDataProvider.FOOTBALL_DATA;
import static es.codeurjc.betsphere.model.importing.TeamResolutionStatus.CREATED;
import static es.codeurjc.betsphere.model.importing.TeamResolutionStatus.LINKED;
import static es.codeurjc.betsphere.model.importing.TeamResolutionStatus.REVIEW_REQUIRED;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.ExternalCompetitionReference;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.repository.CompetitionRepository;
import es.codeurjc.betsphere.repository.ExternalCompetitionReferenceRepository;
import es.codeurjc.betsphere.repository.ExternalTeamReferenceRepository;
import es.codeurjc.betsphere.repository.SportRepository;
import es.codeurjc.betsphere.repository.TeamRepository;
import es.codeurjc.betsphere.service.ExternalTeamService;
import es.codeurjc.betsphere.model.importing.ExternalTeamData;
import es.codeurjc.betsphere.support.MysqlTestConfiguration;
import jakarta.persistence.EntityManager;

@SpringBootTest
@Import(MysqlTestConfiguration.class)
@Transactional
class ExternalTeamServiceIntegrationTest {

    @Autowired private ExternalTeamService service;
    @Autowired private ExternalTeamReferenceRepository references;
    @Autowired private ExternalCompetitionReferenceRepository competitionReferences;
    @Autowired private CompetitionRepository competitions;
    @Autowired private SportRepository sports;
    @Autowired private TeamRepository teams;
    @Autowired private EntityManager entityManager;

    @Test
    void creationAndRepeatedResolutionPersistOneTeamReferenceAndMembership() {
        var competition = mappedCompetition();
        var competitionId = competition.getId();
        var teamCount = teams.count();
        var referenceCount = references.count();

        var created = service.resolve(FOOTBALL_DATA,
                new ExternalTeamData("95", "Import service new team QA", "New team QA", "Spain"), competitionId);
        var teamId = created.team().getId();
        assertThat(created.status()).isEqualTo(CREATED);
        entityManager.flush();
        entityManager.clear();

        var repeated = service.resolve(FOOTBALL_DATA,
                new ExternalTeamData("95", "Completely changed provider name", null, "Changed country"), competitionId);
        entityManager.flush();
        entityManager.clear();

        assertThat(repeated.status()).isEqualTo(LINKED);
        assertThat(repeated.team().getId()).isEqualTo(teamId);
        assertThat(teams.count()).isEqualTo(teamCount + 1);
        assertThat(references.count()).isEqualTo(referenceCount + 1);
        assertThat(teams.findById(teamId).orElseThrow().getName()).isEqualTo("Import service new team QA");
        assertThat(teams.findById(teamId).orElseThrow().getCountry()).isEqualTo("Spain");
        assertThat(competitions.findById(competitionId).orElseThrow().getTeams())
                .extracting(Team::getId).containsExactly(teamId);
    }

    @Test
    void ambiguousNamesHaveNoSideEffectsAndExplicitChoicePersistsTheCuratedTeam() {
        var competitionId = mappedCompetition().getId();
        var first = teams.save(new Team("Review Atletico QA", "Spain", "/images/curated.png"));
        first.setWins(7);
        var second = teams.save(new Team("Review Atletico QA CF", "Spain", null));
        var firstId = first.getId();
        var secondId = second.getId();
        var teamCount = teams.count();
        var referenceCount = references.count();
        var incoming = new ExternalTeamData("78", "Review Atlético QA FC", "Review Atletico QA", "Other country");
        entityManager.flush();
        entityManager.clear();

        var review = service.resolve(FOOTBALL_DATA, incoming, competitionId);

        assertThat(review.status()).isEqualTo(REVIEW_REQUIRED);
        assertThat(review.candidates()).extracting(Team::getId).containsExactlyInAnyOrder(firstId, secondId);
        assertThat(references.count()).isEqualTo(referenceCount);
        assertThat(teams.count()).isEqualTo(teamCount);
        assertThat(competitions.findById(competitionId).orElseThrow().getTeams()).isEmpty();

        service.linkExistingTeam(FOOTBALL_DATA, "78", firstId, competitionId);
        service.linkExistingTeam(FOOTBALL_DATA, "78", firstId, competitionId);
        entityManager.flush();
        entityManager.clear();

        var linked = references.findByProviderAndExternalId(FOOTBALL_DATA, "78").orElseThrow().getTeam();
        assertThat(linked.getId()).isEqualTo(firstId);
        assertThat(linked.getName()).isEqualTo("Review Atletico QA");
        assertThat(linked.getCountry()).isEqualTo("Spain");
        assertThat(linked.getLogoUrl()).isEqualTo("/images/curated.png");
        assertThat(linked.getWins()).isEqualTo(7);
        assertThat(teams.count()).isEqualTo(teamCount);
        assertThat(references.count()).isEqualTo(referenceCount + 1);
        assertThat(competitions.findById(competitionId).orElseThrow().getTeams())
                .extracting(Team::getId).containsExactly(firstId);
        assertThat(service.resolve(FOOTBALL_DATA, incoming, competitionId).status()).isEqualTo(LINKED);
    }

    private Competition mappedCompetition() {
        var football = sports.findByName("Football").orElseThrow();
        var competition = competitions.save(new Competition("Import service league QA", "Spain", football, null));
        competitionReferences.saveAndFlush(new ExternalCompetitionReference(FOOTBALL_DATA, "PD", competition));
        return competition;
    }
}
