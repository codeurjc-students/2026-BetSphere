package es.codeurjc.betsphere.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import es.codeurjc.betsphere.model.ExternalTeamReference;
import es.codeurjc.betsphere.model.SportsDataProvider;

public interface ExternalTeamReferenceRepository extends JpaRepository<ExternalTeamReference, Long> {

    @EntityGraph(attributePaths = "team")
    Optional<ExternalTeamReference> findByProviderAndExternalId(SportsDataProvider provider, String externalId);

    Optional<ExternalTeamReference> findByProviderAndTeamId(SportsDataProvider provider, Long teamId);

    @Modifying
    @Query("delete from ExternalTeamReference reference where reference.team.id = :teamId")
    void deleteByTeamId(@Param("teamId") Long teamId);
}
