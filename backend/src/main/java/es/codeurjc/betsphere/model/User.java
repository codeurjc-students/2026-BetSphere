package es.codeurjc.betsphere.model;

import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.List;
import org.hibernate.annotations.DynamicUpdate;

import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.OneToMany;
import jakarta.persistence.CascadeType;

@Entity 
@DynamicUpdate
@Table(name="users")
public class User {
    
    @Id 
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String username;

    @Column(unique = true, nullable = false)
    private String email;

    @Column(nullable = false)
    private String password;

    @ElementCollection(fetch = FetchType.EAGER)
    private List<String> roles;
    @Column(precision = 19, scale = 2)
    private BigDecimal virtualBalance = new BigDecimal("0.00");
    @OneToMany(mappedBy = "user", cascade = CascadeType.REMOVE)
    private List<WalletMovement> walletMovements;
    private String avatarUrl;
    private Boolean verified18;
    private LocalDate birthDate;

    public User() {}

    public User(String email, String password, List<String> roles) {
        this.email = email;
        this.password = password;
        this.roles = roles;
    }

    public User(String username, String email, String password, List<String> roles, LocalDate birthDate) {
        this.username = username;
        this.email = email;
        this.password = password;
        this.roles = roles;
        this.birthDate = birthDate;
        this.verified18 = true; 
        this.virtualBalance = new BigDecimal("0.00");
    }

    public String getPassword() {
        return this.password;
    }

    public String getUsername() {
        return username;
    }

    // --- GETTERS & SETTERS  ---

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public void setUsername(String username) { this.username = username; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public void setPassword(String password) { this.password = password; }
    public List<String> getRoles() {return roles;}
    public void setRole(List<String> roles) { this.roles = roles; }
    public BigDecimal getVirtualBalance() { return virtualBalance; }
    public void setVirtualBalance(BigDecimal virtualBalance) { this.virtualBalance = virtualBalance; }
    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }
    public Boolean getVerified18() { return verified18; }
    public void setVerified18(Boolean verified18) { this.verified18 = verified18; }
    public LocalDate getBirthDate() { return birthDate; }
    public void setBirthDate(LocalDate birthDate) { this.birthDate = birthDate; }
}


