package es.codeurjc.betsphere.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.NoSuchElementException;
import java.util.Objects;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import es.codeurjc.betsphere.model.User;
import es.codeurjc.betsphere.model.WalletMovement;
import es.codeurjc.betsphere.model.WalletMovement.Type;
import es.codeurjc.betsphere.repository.UserRepository;
import es.codeurjc.betsphere.repository.WalletMovementRepository;

@Service
@Transactional
public class WalletService implements ApplicationRunner {
    @PersistenceContext
    private EntityManager entityManager;
    private final UserRepository users;
    private final WalletMovementRepository movements;

    public WalletService(UserRepository users, WalletMovementRepository movements) {
        this.users = users;
        this.movements = movements;
    }

    public WalletMovement credit(Long userId, WalletMovement request) {
        Type type = request.getType();
        if (type != Type.TEST_CREDIT && type != Type.DEPOSIT && type != Type.BET_PAYOUT) {
            throw new IllegalArgumentException("Invalid credit type.");
        }
        return apply(lock(userId), type, positive(request.getAmount()), request.getReference(), null);
    }

    public WalletMovement debit(Long userId, WalletMovement request) {
        Type type = request.getType();
        if (type != Type.BET_STAKE && type != Type.WITHDRAWAL) {
            throw new IllegalArgumentException("Invalid debit type.");
        }
        return apply(lock(userId), type, positive(request.getAmount()).negate(), request.getReference(), null);
    }

    public WalletMovement reverse(Long userId, Long movementId, String reference) {
        User user = lock(userId);
        WalletMovement original = movements.findByIdAndUserId(movementId, userId)
                .orElseThrow(() -> new NoSuchElementException("Wallet movement not found."));
        if (original.getType() == Type.REVERSAL || original.getType() == Type.OPENING) {
            throw new IllegalArgumentException("This movement cannot be reversed.");
        }
        return apply(user, Type.REVERSAL, original.getAmount().negate(), reference, movementId);
    }

    @Transactional(readOnly = true)
    public User balance(Long userId) {
        return users.findById(userId).orElseThrow(() -> new NoSuchElementException("User not found."));
    }

    @Transactional(readOnly = true)
    public Page<WalletMovement> history(Long userId, Pageable pageable) {
        return movements.findByUserIdOrderByIdDesc(userId, pageable);
    }

    /** Hibernate updates the schema; existing balances receive their opening entry in Java. */
    @Override
    public void run(ApplicationArguments arguments) {
        initializeExistingBalances();
    }

    public void initializeExistingBalances() {
        for (User account : users.findAll()) {
            User user = lock(account.getId());
            if (!movements.existsByUserId(user.getId())) {
                BigDecimal opening = user.getVirtualBalance() == null ? new BigDecimal("0.00")
                        : user.getVirtualBalance().setScale(2, RoundingMode.HALF_UP);
                if (opening.signum() < 0 || opening.precision() > 19) {
                    throw new IllegalStateException("Invalid existing virtual balance for user " + user.getId());
                }
                user.setVirtualBalance(opening);
                movements.save(new WalletMovement(user, Type.OPENING, opening, "opening", null));
            }
        }
    }

    private User lock(Long userId) {
        User user = users.findByIdForWallet(userId).orElseThrow(() -> new NoSuchElementException("User not found."));
        // A caller may already have loaded this user before waiting for the wallet lock.
        entityManager.refresh(user, LockModeType.PESSIMISTIC_WRITE);
        return user;
    }

    private BigDecimal positive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) throw new IllegalArgumentException("Amount must be positive.");
        try {
            BigDecimal exact = amount.setScale(2, RoundingMode.UNNECESSARY);
            if (exact.precision() > 19) throw new IllegalArgumentException("Amount is too large.");
            return exact;
        } catch (ArithmeticException error) {
            throw new IllegalArgumentException("Amount must have at most two decimal places.");
        }
    }

    private WalletMovement apply(User user, Type type, BigDecimal amount, String reference, Long reversedId) {
        if (reference == null || !reference.matches("[A-Za-z0-9:_-]{1,100}")) {
            throw new IllegalArgumentException("Reference must contain 1 to 100 letters, digits, colons, underscores or hyphens.");
        }
        WalletMovement existing = movements.findByUserIdAndReference(user.getId(), reference).orElse(null);
        if (existing != null) {
            if (existing.getType() != type || existing.getAmount().compareTo(amount) != 0
                    || !Objects.equals(existing.getReversedMovementId(), reversedId)) {
                throw new IllegalStateException("Reference already used for a different wallet operation.");
            }
            return existing;
        }
        if (reversedId != null && movements.findByReversedMovementId(reversedId).isPresent()) {
            throw new IllegalStateException("Movement already reversed.");
        }
        BigDecimal balance = user.getVirtualBalance().add(amount);
        if (balance.signum() < 0) throw new IllegalArgumentException("Insufficient virtual balance.");
        if (balance.precision() > 19) throw new IllegalArgumentException("Balance is too large.");
        user.setVirtualBalance(balance);
        return movements.saveAndFlush(new WalletMovement(user, type, amount, reference, reversedId));
    }
}
