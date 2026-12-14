package es.codeurjc.betsphere.repository;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import es.codeurjc.betsphere.model.WalletMovement;

public interface WalletMovementRepository extends JpaRepository<WalletMovement, Long> {
    boolean existsByUserId(Long userId);
    Optional<WalletMovement> findByUserIdAndReference(Long userId, String reference);
    Optional<WalletMovement> findByIdAndUserId(Long id, Long userId);
    Optional<WalletMovement> findByReversedMovementId(Long id);
    Page<WalletMovement> findByUserIdOrderByIdDesc(Long userId, Pageable pageable);
}
