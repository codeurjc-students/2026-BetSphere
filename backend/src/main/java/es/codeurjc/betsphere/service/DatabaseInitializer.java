package es.codeurjc.betsphere.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.model.User;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.model.Sport;
import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.repository.TeamRepository;
import es.codeurjc.betsphere.repository.SportRepository;
import es.codeurjc.betsphere.repository.CompetitionRepository;
import es.codeurjc.betsphere.repository.MatchRepository;
import es.codeurjc.betsphere.repository.UserRepository;
import software.amazon.awssdk.core.exception.SdkException;

@Service
@ConditionalOnProperty(name = "betsphere.seeder.enabled", havingValue = "true")
public class DatabaseInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatabaseInitializer.class);

    private final MatchRepository matchRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TeamRepository teamRepository;
    private final SportRepository sportRepository;
    private final CompetitionRepository competitionRepository;
    private final ImageStorageService imageStorage;
    private final String demoAdminPassword;
    private final String demoUserPassword;

    public DatabaseInitializer(MatchRepository matchRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            TeamRepository teamRepository,
            SportRepository sportRepository,
            CompetitionRepository competitionRepository,
            ImageStorageService imageStorage,
            @Value("${betsphere.seeder.admin-password:${BETSPHERE_DEMO_ADMIN_PASSWORD:}}") String demoAdminPassword,
            @Value("${betsphere.seeder.user-password:${BETSPHERE_DEMO_USER_PASSWORD:}}") String demoUserPassword) {
        this.matchRepository = matchRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.teamRepository = teamRepository;
        this.sportRepository = sportRepository;
        this.competitionRepository = competitionRepository;
        this.imageStorage = imageStorage;
        this.demoAdminPassword = demoAdminPassword;
        this.demoUserPassword = demoUserPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        // Seed sports independently so existing matches cannot prevent setup.
        Sport football = getOrCreateSport("Football", ScoreRule.FOOTBALL);
        Sport basketball = getOrCreateSport("Basketball", ScoreRule.BASKETBALL);
        Sport tennis = getOrCreateSport("Tennis", ScoreRule.TENNIS);

        Competition premierLeague = getOrCreateCompetition("Premier League", "England", football);
        Competition laLiga = getOrCreateCompetition("La Liga", "Spain", football);
        Competition bundesliga = getOrCreateCompetition("Bundesliga", "Germany", football);
        Competition euroleague = getOrCreateCompetition("EuroLeague", "Europe", basketball);
        Competition atpTour = getOrCreateCompetition("ATP Tour", "International", tennis);
        if (atpTour.getDefaultBestOfSets() == null) {
            atpTour.setDefaultBestOfSets(3);
            competitionRepository.save(atpTour);
        }

        Team manCity = getOrCreateTeam("Manchester City", "England");
        Team arsenal = getOrCreateTeam("Arsenal", "England");
        Team liverpool = getOrCreateTeam("Liverpool", "England");
        Team realMadrid = getOrCreateTeam("Real Madrid", "Spain");
        Team barcelona = getOrCreateTeam("Barcelona", "Spain");
        Team atletico = getOrCreateTeam("Atletico Madrid", "Spain");
        Team bayern = getOrCreateTeam("Bayern Munich", "Germany");
        Team dortmund = getOrCreateTeam("Borussia Dortmund", "Germany");
        Team alba = getOrCreateTeam("ALBA Berlin", "Germany");
        Team olympiacos = getOrCreateTeam("Olympiacos", "Greece");
        Team nadal = getOrCreateTeam("Rafael Nadal", "Spain");
        Team alcaraz = getOrCreateTeam("Carlos Alcaraz", "Spain");

        addTeams(premierLeague, manCity, arsenal, liverpool);
        addTeams(laLiga, realMadrid, barcelona, atletico);
        addTeams(bundesliga, bayern, dortmund);
        addTeams(euroleague, alba, olympiacos);
        addTeams(atpTour, nadal, alcaraz);

        // Add missing example matches without duplicating them on every startup.
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        createMatchIfMissing("Manchester City", "Arsenal", now.plusDays(2), 1.95, 3.60, 4.00,
                "SCHEDULED", manCity, arsenal, premierLeague);
        createMatchIfMissing("Liverpool", "Manchester City", now.plusDays(4), 2.45, 3.50, 2.70,
                "SCHEDULED", liverpool, manCity, premierLeague);
        createMatchIfMissing("Real Madrid", "Barcelona", now.plusDays(3), 2.10, 3.40, 3.10,
                "SCHEDULED", realMadrid, barcelona, laLiga);
        createMatchIfMissing("Atletico Madrid", "Real Madrid", now.plusDays(6), 2.80, 3.20, 2.45,
                "SCHEDULED", atletico, realMadrid, laLiga);
        createMatchIfMissing("Bayern Munich", "Borussia Dortmund", now.plusDays(5), 1.60, 4.20, 5.50,
                "SCHEDULED", bayern, dortmund, bundesliga);
        createMatchIfMissing("ALBA Berlin", "Olympiacos", now.plusDays(7), 2.60, 0.0, 1.50,
                "SCHEDULED", alba, olympiacos, euroleague);
        createMatchIfMissing("Rafael Nadal", "Carlos Alcaraz", now.plusDays(8), 3.20, 0.0, 1.30,
                "SCHEDULED", nadal, alcaraz, atpTour);

        // Users
        if (userRepository.count() == 0 && !demoAdminPassword.isBlank() && !demoUserPassword.isBlank()) {
            User admin = new User();
            admin.setUsername("admin");
            admin.setEmail("admin@betsphere.com");
            admin.setPassword(passwordEncoder.encode(demoAdminPassword));
            admin.setRole(List.of("ROLE_ADMIN", "ROLE_REGISTERED"));

            User user = new User();
            user.setUsername("user");
            user.setEmail("user@betsphere.com");
            user.setPassword(passwordEncoder.encode(demoUserPassword));
            user.setRole(List.of("ROLE_REGISTERED"));

            userRepository.saveAll(List.of(admin, user));
            log.info("Users initialized with dummy data.");
        }

        seedCatalogImages(List.of(football, basketball, tennis),
                List.of(premierLeague, laLiga, bundesliga, euroleague, atpTour),
                List.of(manCity, arsenal, liverpool, realMadrid, barcelona, atletico, bayern, dortmund,
                        alba, olympiacos, nadal, alcaraz));
    }

    private void seedCatalogImages(List<Sport> sports, List<Competition> competitions, List<Team> teams) {
        try {
            imageStorage.ensureBucketExists();
            for (Sport sport : sports) {
                sport.setIconUrl(seedImage("sports", sport.getName(), sport.getIconUrl()));
            }
            for (Competition competition : competitions) {
                competition.setIconUrl(seedImage("competitions", competition.getName(), competition.getIconUrl()));
            }
            for (Team team : teams) {
                team.setLogoUrl(seedImage("teams", team.getName(), team.getLogoUrl()));
            }
        } catch (SdkException e) {
            log.warn("Could not seed catalog images in object storage. They will be retried on startup: {}",
                    e.getMessage());
        }
    }

    private String seedImage(String category, String name, String currentUrl) {
        String filename = name.toLowerCase(Locale.ROOT).replace(' ', '-');
        String relativePath = category + "/" + filename;
        String previousCatalogPath = "demo-images/catalog/" + relativePath;
        String path = previousCatalogPath + ".png";
        String key = imageKey(path);
        String url = imageStorage.publicUrl(key);
        String firstDemoUrl = imageStorage.publicUrl(imageKey("demo-images/" + relativePath + ".png"));
        String previousCatalogUrl = imageStorage.publicUrl(imageKey(previousCatalogPath));
        if (currentUrl != null && !currentUrl.equals(url)
                && !currentUrl.equals(firstDemoUrl) && !currentUrl.equals(previousCatalogUrl)) {
            return currentUrl;
        }

        try (var input = new ClassPathResource(path).getInputStream()) {
            imageStorage.storeIfMissing(key, input.readAllBytes(), MediaType.IMAGE_PNG_VALUE);
            return url;
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read demo image " + path, e);
        }
    }

    private String imageKey(String path) {
        return UUID.nameUUIDFromBytes(path.getBytes(StandardCharsets.UTF_8)).toString();
    }

    private Sport getOrCreateSport(String name, ScoreRule scoreRule) {
        Sport sport = sportRepository.findAll().stream()
                .filter(existing -> existing.getName().equalsIgnoreCase(name))
                .findFirst()
                .orElseGet(() -> sportRepository.save(new Sport(name, null)));
        if (sport.getScoreRule() == null) {
            sport.setScoreRule(scoreRule);
            sportRepository.save(sport);
        }
        return sport;
    }

    private Competition getOrCreateCompetition(String name, String country, Sport sport) {
        return competitionRepository.findAll().stream()
                .filter(competition -> competition.getName().equalsIgnoreCase(name))
                .findFirst()
                .orElseGet(() -> competitionRepository.save(new Competition(name, country, sport, null)));
    }

    private Team getOrCreateTeam(String name, String country) {
        return teamRepository.findAll().stream()
                .filter(team -> team.getName().equalsIgnoreCase(name))
                .findFirst()
                .orElseGet(() -> teamRepository.save(new Team(name, country, null)));
    }

    private void addTeams(Competition competition, Team... teams) {
        for (Team team : teams) {
            if (competition.getTeams().stream().noneMatch(existing -> existing.getId().equals(team.getId()))) {
                competition.getTeams().add(team);
            }
        }
        competitionRepository.save(competition);
    }

    private void createMatchIfMissing(String home, String away, LocalDateTime date,
            double homeOdds, double drawOdds, double awayOdds, String status,
            Team homeTeam, Team awayTeam, Competition competition) {
        boolean exists = matchRepository.findAll().stream().anyMatch(match ->
                match.getHomeTeam().equalsIgnoreCase(home)
                        && match.getAwayTeam().equalsIgnoreCase(away)
                        && match.getCompetition() != null
                        && match.getCompetition().getId().equals(competition.getId()));
        if (!exists) {
            Match match = new Match(home, away, date, homeOdds, drawOdds, awayOdds, status);
            match.setHomeTeamRef(homeTeam);
            match.setAwayTeamRef(awayTeam);
            match.setCompetition(competition);
            matchRepository.save(match);
        }
    }
}
