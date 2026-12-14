package es.codeurjc.betsphere.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;

import es.codeurjc.betsphere.model.User;

public interface UserRepository extends JpaRepository<User, Long>{
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForWallet(Long id);
    
    Optional<User> findByEmail(String email);

    Optional<User> findByUsername(String username);
}
