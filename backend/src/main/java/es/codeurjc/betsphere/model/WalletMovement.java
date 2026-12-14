package es.codeurjc.betsphere.model;

import java.math.BigDecimal;
import java.time.Instant;
import jakarta.persistence.*;

@Entity
@Table(name = "wallet_movement", uniqueConstraints = {
        @UniqueConstraint(name = "uk_wallet_reference", columnNames = {"user_id", "reference"}),
        @UniqueConstraint(name = "uk_wallet_reversal", columnNames = "reversed_movement_id")})
public class WalletMovement {
    public enum Type { OPENING, TEST_CREDIT, DEPOSIT, BET_STAKE, BET_PAYOUT, WITHDRAWAL, REVERSAL }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;
    @Enumerated(EnumType.STRING)
    private Type type;
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;
    @Column(nullable = false, length = 100)
    private String reference;
    @Column(nullable = false)
    private Instant createdAt;
    // ID rather than an entity association: a reversal is an immutable compensating entry.
    private Long reversedMovementId;

    public WalletMovement() { }

    public WalletMovement(User user, Type type, BigDecimal amount, String reference, Long reversedMovementId) {
        this.user = user;
        this.type = type;
        this.amount = amount;
        this.reference = reference;
        this.reversedMovementId = reversedMovementId;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public void setReference(String reference) { this.reference = reference; }
    public void setType(Type type) { this.type = type; }
    public Type getType() { return type; }
    public BigDecimal getAmount() { return amount; }
    public String getReference() { return reference; }
    public Instant getCreatedAt() { return createdAt; }
    public Long getReversedMovementId() { return reversedMovementId; }
}
