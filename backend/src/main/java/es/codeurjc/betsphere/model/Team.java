package es.codeurjc.betsphere.model;

import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "teams")
public class Team {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    private String country;
    
    private String logoUrl;

    @OneToMany(mappedBy = "team")
    private List<TeamStatistics> statistics = new ArrayList<>();

    @ManyToMany(mappedBy = "teams")
    private List<Competition> competitions = new ArrayList<>();

    public Team() {}

    public Team(String name, String country, String logoUrl) {
        this.name = name;
        this.country = country;
        this.logoUrl = logoUrl;
    }

    // Getters & Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getCountry() { return country; }
    public void setCountry(String country) { this.country = country; }

    public String getLogoUrl() { return logoUrl; }
    public void setLogoUrl(String logoUrl) { this.logoUrl = logoUrl; }

    public List<TeamStatistics> getStatistics() { return statistics; }

    public List<Competition> getCompetitions() { return competitions; }
    public void setCompetitions(List<Competition> competitions) { this.competitions = competitions; }
}
