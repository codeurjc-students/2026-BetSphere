package es.codeurjc.betsphere.repository;

import java.util.Optional;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import es.codeurjc.betsphere.model.ExternalMatchReference;
import es.codeurjc.betsphere.model.SportsDataProvider;
import es.codeurjc.betsphere.model.ScoreRule;
import java.time.LocalDateTime;
import org.springframework.data.domain.Pageable;

public interface ExternalMatchReferenceRepository extends JpaRepository<ExternalMatchReference, Long> {

    @Query("select reference.match.id from ExternalMatchReference reference "
            + "where reference.provider = :provider and reference.syncPaused = false "
            + "and reference.match.competition.sport.scoreRule = :scoreRule "
            + "and reference.match.gameStatus in ('SCHEDULED', 'PLAYING', 'LIVE', 'POSTPONED') "
            + "and reference.match.matchDate between :fromDate and :toDate "
            + "and reference.match.id > :afterId order by reference.match.id")
    List<Long> findEligibleMatchIds(@Param("provider") SportsDataProvider provider, @Param("scoreRule") ScoreRule scoreRule,
            @Param("fromDate") LocalDateTime fromDate, @Param("toDate") LocalDateTime toDate,
            @Param("afterId") Long afterId, Pageable pageable);

    @Query("select reference.match.id from ExternalMatchReference reference "
            + "where reference.provider = :provider and reference.syncPaused = false "
            + "and reference.match.competition.sport.scoreRule = :scoreRule "
            + "and reference.match.gameStatus in ('SCHEDULED', 'PLAYING', 'LIVE', 'POSTPONED') "
            + "and reference.match.matchDate < :beforeDate "
            + "and reference.match.id > :afterId order by reference.match.id")
    List<Long> findOverdueMatchIds(@Param("provider") SportsDataProvider provider, @Param("scoreRule") ScoreRule scoreRule,
            @Param("beforeDate") LocalDateTime beforeDate, @Param("afterId") Long afterId, Pageable pageable);

    @Query("select reference.match.id from ExternalMatchReference reference "
            + "where reference.match.competition.id = :competitionId and reference.provider = :provider "
            + "order by reference.match.id")
    List<Long> findMatchIdsByCompetitionIdAndProvider(@Param("competitionId") Long competitionId,
            @Param("provider") SportsDataProvider provider);

    @EntityGraph(attributePaths = {"match", "match.homeTeamRef", "match.awayTeamRef", "match.competition"})
    Optional<ExternalMatchReference> findByProviderAndExternalId(SportsDataProvider provider, Long externalId);

    @EntityGraph(attributePaths = "match")
    Optional<ExternalMatchReference> findByMatchId(Long matchId);

    // Read a scalar after acquiring the match lock, bypassing any pre-HTTP managed entity snapshot.
    @Query("select reference.syncPaused from ExternalMatchReference reference where reference.match.id = :matchId")
    Optional<Boolean> findSyncPausedByMatchId(@Param("matchId") Long matchId);

    @Query("select reference.match.id from ExternalMatchReference reference "
            + "where reference.provider = :provider and reference.externalId = :externalId")
    Optional<Long> findMatchIdByProviderAndExternalId(@Param("provider") SportsDataProvider provider,
            @Param("externalId") Long externalId);

    // Delete managed references as entities so none remain pointing to the removed match at flush.
    void deleteByMatchId(Long matchId);
}
