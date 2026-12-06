package es.codeurjc.betsphere.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import es.codeurjc.betsphere.model.Competition;
import org.springframework.data.jpa.repository.EntityGraph;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface CompetitionRepository extends JpaRepository<Competition, Long>{

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select competition from Competition competition where competition.id = :id")
    Optional<Competition> findByIdForUpdate(@Param("id") Long id);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    @Override
    @EntityGraph(attributePaths = {"sport", "matches", "matches.homeTeamRef", "matches.awayTeamRef"})
    List<Competition> findAll();

    @Override
    @EntityGraph(attributePaths = {"sport", "matches", "matches.homeTeamRef", "matches.awayTeamRef", "teams"})
    Optional<Competition> findById(Long id);

    @EntityGraph(attributePaths = {"sport", "matches", "matches.homeTeamRef", "matches.awayTeamRef"})
    List<Competition> findBySportId(Long sportId);
    
}
