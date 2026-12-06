package es.codeurjc.betsphere.repository;

import java.util.Optional;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import es.codeurjc.betsphere.model.ExternalMatchReference;
import es.codeurjc.betsphere.model.SportsDataProvider;

public interface ExternalMatchReferenceRepository extends JpaRepository<ExternalMatchReference, Long> {

    @Query("select reference.match.id from ExternalMatchReference reference "
            + "where reference.match.competition.id = :competitionId and reference.provider = :provider "
            + "order by reference.match.id")
    List<Long> findMatchIdsByCompetitionIdAndProvider(@Param("competitionId") Long competitionId,
            @Param("provider") SportsDataProvider provider);

    @EntityGraph(attributePaths = {"match", "match.homeTeamRef", "match.awayTeamRef", "match.competition"})
    Optional<ExternalMatchReference> findByProviderAndExternalId(SportsDataProvider provider, Long externalId);

    @EntityGraph(attributePaths = "match")
    Optional<ExternalMatchReference> findByMatchId(Long matchId);

    @Query("select reference.match.id from ExternalMatchReference reference "
            + "where reference.provider = :provider and reference.externalId = :externalId")
    Optional<Long> findMatchIdByProviderAndExternalId(@Param("provider") SportsDataProvider provider,
            @Param("externalId") Long externalId);

    @Modifying
    @Query("delete from ExternalMatchReference reference where reference.match.id = :matchId")
    void deleteByMatchId(@Param("matchId") Long matchId);
}
