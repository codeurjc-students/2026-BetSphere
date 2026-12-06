package es.codeurjc.betsphere.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import es.codeurjc.betsphere.model.ExternalCompetitionReference;
import es.codeurjc.betsphere.model.SportsDataProvider;

public interface ExternalCompetitionReferenceRepository extends JpaRepository<ExternalCompetitionReference, Long> {

    @EntityGraph(attributePaths = {"competition", "competition.sport"})
    Optional<ExternalCompetitionReference> findByProviderAndCompetitionCode(
            SportsDataProvider provider, String competitionCode);

    @EntityGraph(attributePaths = {"competition", "competition.sport"})
    Optional<ExternalCompetitionReference> findByCompetitionId(Long competitionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select reference from ExternalCompetitionReference reference where reference.competition.id = :competitionId")
    Optional<ExternalCompetitionReference> findByCompetitionIdForUpdate(@Param("competitionId") Long competitionId);

    @Modifying
    @Query("delete from ExternalCompetitionReference reference where reference.competition.id = :competitionId")
    void deleteByCompetitionId(@Param("competitionId") Long competitionId);
}
