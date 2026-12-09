package es.codeurjc.betsphere.e2e.ui;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.MatchScore;
import es.codeurjc.betsphere.model.ExternalMatchReference;
import es.codeurjc.betsphere.model.SportsDataProvider;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;
import es.codeurjc.betsphere.client.footballdata.FootballDataClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import java.time.Instant;
import java.util.List;
import static org.mockito.Mockito.when;
import java.time.Duration;
import java.time.LocalDateTime;
import java.nio.file.Files;
import java.nio.file.Path;

import java.awt.image.BufferedImage;

import javax.imageio.ImageIO;

import es.codeurjc.betsphere.support.BrowserTestSupport;

class BetSphereUiE2ETest extends BrowserTestSupport {

    @Autowired
    private ExternalMatchReferenceRepository synchronizationReferences;
    @MockitoBean
    private FootballDataClient provider;

    @Test
    void liveScoresRefreshAndAdministratorCanPauseCorrectAndResume(ChromeDriver driver) throws Exception {
        Match match = createOperationsMatch("La Liga", "Real Madrid", "Barcelona", null);
        match.setGameStatus("PLAYING");
        match.setScore(MatchScore.totals(0, 0));
        matchRepository.save(match);
        ExternalMatchReference reference = new ExternalMatchReference(SportsDataProvider.FOOTBALL_DATA, 9900003L, match);
        reference.setLastSuccessfulSyncAt(Instant.now());
        synchronizationReferences.save(reference);
        when(provider.fetchMatches(List.of(9900003L))).thenReturn(List.of());
        String baseUrl = "http://127.0.0.1:" + FRONTEND_PORT;
        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        try {
            driver.manage().window().setSize(new org.openqa.selenium.Dimension(1280, 900));
            driver.get(baseUrl + "/match/" + match.getId());
            wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("[aria-label='Score 0 – 0']")));
            wait.until(ExpectedConditions.textToBePresentInElementLocated(By.cssSelector(".match-synchronization"), "Data up to date"));
            saveOperationsScreenshot(driver, "synchronization-public-desktop");
            match.setScore(MatchScore.totals(1, 0));
            matchRepository.save(match);
            wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("[aria-label='Score 1 – 0']")));
            assertThat(driver.getCurrentUrl()).endsWith("/match/" + match.getId());

            openAdminTab(driver, "Matches");
            driver.get(baseUrl + "/admin/matches/" + match.getId());
            By pause = By.xpath("//button[normalize-space()='Pause synchronization']");
            wait.until(ExpectedConditions.elementToBeClickable(pause));
            assertThat(driver.findElement(By.id("score-home")).isEnabled()).isFalse();
            activateWithKeyboard(driver, wait, pause);
            wait.until(ExpectedConditions.elementToBeClickable(By.id("score-home")));
            assertThat(driver.findElement(By.xpath("//button[normalize-space()='Synchronize now']")).isEnabled()).isFalse();
            setOperationsInput(driver, "score-home", "2");
            saveOperationsScore(driver, wait);
            assertThat(matchRepository.findById(match.getId()).orElseThrow().getScore()).isEqualTo(MatchScore.totals(2, 0));
            driver.manage().window().setSize(new org.openqa.selenium.Dimension(400, 900));
            driver.executeCdpCommand("Emulation.setDeviceMetricsOverride", java.util.Map.of(
                    "width", 400, "height", 900, "deviceScaleFactor", 1, "mobile", false));
            assertThat(((Number) driver.executeScript("return window.innerWidth")).intValue()).isEqualTo(400);
            By resume = By.xpath("//button[normalize-space()='Resume synchronization']");
            activateWithKeyboard(driver, wait, resume);
            wait.until(ExpectedConditions.elementToBeClickable(pause));
            assertThat(driver.findElement(By.id("score-home")).isEnabled()).isFalse();
            assertThat(((Number) driver.executeScript("return document.documentElement.scrollWidth <= window.innerWidth ? 0 : 1")).intValue()).isZero();
            saveOperationsScreenshot(driver, "synchronization-admin-mobile");
            activateWithKeyboard(driver, wait, By.xpath("//button[normalize-space()='Synchronize now']"));
            wait.until(ExpectedConditions.textToBePresentInElementLocated(By.cssSelector("[role='alert']"), "The provider did not return this match"));
            assertThat(matchRepository.findById(match.getId()).orElseThrow().getScore()).isEqualTo(MatchScore.totals(2, 0));
            driver.get(baseUrl + "/match/" + match.getId());
            wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("[aria-label='Score 2 – 0']")));
            saveOperationsScreenshot(driver, "synchronization-public-mobile");
            driver.executeCdpCommand("Emulation.clearDeviceMetricsOverride", java.util.Map.of());
        } finally {
            synchronizationReferences.deleteById(reference.getId());
            matchRepository.deleteById(match.getId());
        }
    }

    @Test
    void calendarStartsTodayAndAdminMenuOpensScoreSynchronization(ChromeDriver driver) throws Exception {
        java.time.LocalDate today = java.time.LocalDate.now();
        Match tomorrow = matchRepository.save(new Match("Tomorrow United", "Visitor", today.plusDays(1).atTime(18, 0), 2.0, 3.0, 4.0, "SCHEDULED"));
        String baseUrl = "http://127.0.0.1:" + FRONTEND_PORT;
        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        driver.manage().window().setSize(new org.openqa.selenium.Dimension(1280, 900));
        driver.get(baseUrl + "/matches");
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".calendar-day[aria-label='" + today + "'][aria-pressed='true']")));
        assertThat(driver.findElements(MATCH_LINKS)).hasSize(1);
        assertThat(driver.findElements(By.xpath("//button[normalize-space()='Finished']"))).isEmpty();
        saveOperationsScreenshot(driver, "calendar-desktop");
        activateWithKeyboard(driver, wait, By.cssSelector("button[aria-label='Next day']"));
        wait.until(ExpectedConditions.urlContains("date=" + today.plusDays(1)));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("main a[href='/match/" + tomorrow.getId() + "']")));
        driver.manage().window().setSize(new org.openqa.selenium.Dimension(400, 900));
        driver.executeCdpCommand("Emulation.setDeviceMetricsOverride", java.util.Map.of("width", 400, "height", 900, "deviceScaleFactor", 1, "mobile", false));
        assertThat(((Number) driver.executeScript("return document.documentElement.scrollWidth <= window.innerWidth ? 0 : 1")).intValue()).isZero();
        saveOperationsScreenshot(driver, "calendar-mobile");
        activateWithKeyboard(driver, wait, By.xpath("//button[normalize-space()='All dates']"));
        wait.until(ExpectedConditions.elementToBeClickable(By.xpath("//button[normalize-space()='Finished']")));
        driver.executeCdpCommand("Emulation.clearDeviceMetricsOverride", java.util.Map.of());
        driver.manage().window().setSize(new org.openqa.selenium.Dimension(1280, 900));
        openAdminTab(driver, "Matches");
        saveOperationsScreenshot(driver, "admin-tasks-desktop");
        activateWithKeyboard(driver, wait, By.id("admin-navigation"));
        saveOperationsScreenshot(driver, "admin-menu-desktop");
        activateWithKeyboard(driver, wait, By.cssSelector(".admin-navigation a[href='/admin/matches']"));
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.tagName("h1"), "Scores & synchronization"));
        assertThat(driver.getCurrentUrl()).endsWith("/admin/matches");
        driver.manage().window().setSize(new org.openqa.selenium.Dimension(400, 900));
        driver.executeCdpCommand("Emulation.setDeviceMetricsOverride", java.util.Map.of("width", 400, "height", 900, "deviceScaleFactor", 1, "mobile", false));
        activateWithKeyboard(driver, wait, By.cssSelector("button[aria-label='Toggle navigation']"));
        activateWithKeyboard(driver, wait, By.id("admin-navigation"));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".admin-navigation .dropdown-menu.show")));
        assertThat(((Number) driver.executeScript("return document.documentElement.scrollWidth <= window.innerWidth ? 0 : 1")).intValue()).isZero();
        saveOperationsScreenshot(driver, "admin-menu-mobile");
        new org.openqa.selenium.interactions.Actions(driver).sendKeys(Keys.ESCAPE).perform();
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.cssSelector(".admin-navigation .dropdown-menu.show")));
        activateWithKeyboard(driver, wait, By.id("admin-navigation"));
        activateWithKeyboard(driver, wait, By.cssSelector(".admin-navigation a[href='/admin/imports']"));
        wait.until(ExpectedConditions.urlToBe(baseUrl + "/admin/imports"));
        driver.executeCdpCommand("Emulation.clearDeviceMetricsOverride", java.util.Map.of());
    }

    @Test
    void competitionAndTeamReuseTheDailyCalendar(ChromeDriver driver) throws Exception {
        Match fixture = createOperationsMatch("La Liga", "Real Madrid", "Barcelona", null);
        java.time.LocalDate tomorrow = java.time.LocalDate.now().plusDays(1);
        fixture.setMatchDate(tomorrow.atTime(18, 0));
        matchRepository.save(fixture);
        String baseUrl = "http://127.0.0.1:" + FRONTEND_PORT;
        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        driver.manage().window().setSize(new org.openqa.selenium.Dimension(1280, 900));
        driver.get(baseUrl + "/competition/" + fixture.getCompetition().getId());
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".calendar-day[aria-pressed='true']")));
        assertThat(driver.findElements(MATCH_LINKS)).isEmpty();
        activateWithKeyboard(driver, wait, By.cssSelector("button[aria-label='Next day']"));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("main a[href='/match/" + fixture.getId() + "']")));
        saveOperationsScreenshot(driver, "competition-calendar-desktop");
        driver.manage().window().setSize(new org.openqa.selenium.Dimension(400, 900));
        driver.executeCdpCommand("Emulation.setDeviceMetricsOverride", java.util.Map.of("width", 400, "height", 900, "deviceScaleFactor", 1, "mobile", false));
        assertThat(((Number) driver.executeScript("return document.documentElement.scrollWidth <= window.innerWidth ? 0 : 1")).intValue()).isZero();
        saveOperationsScreenshot(driver, "competition-calendar-mobile");
        driver.get(baseUrl + "/team/" + fixture.getHomeTeamRef().getId() + "?date=" + tomorrow);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("main a[href='/match/" + fixture.getId() + "']")));
        saveOperationsScreenshot(driver, "team-calendar-mobile");
        activateWithKeyboard(driver, wait, By.xpath("//button[normalize-space()='All dates']"));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.xpath("//button[normalize-space()='Finished']")));
        driver.executeCdpCommand("Emulation.clearDeviceMetricsOverride", java.util.Map.of());
    }

    private static final By MATCH_LINKS = By.cssSelector("main a[href^='/match/']");

    @Test
    void mainPageShowsMatches(ChromeDriver driver) {
        try {
            driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/matches?date=all");

            WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(60));
            wait.until(ExpectedConditions.textToBePresentInElementLocated(By.tagName("body"), "Real Madrid"));

            String bodyText = driver.findElement(By.tagName("body")).getText();
            assertThat(bodyText).contains("Real Madrid");
            assertThat(bodyText).contains("Barcelona");
        } finally {
            driver.quit();
        }
    }

    @Test
    void loadMoreAppendsFinalPageOfMatches(ChromeDriver driver) {
        for (int i = 1; i <= 10; i++) {
            matchRepository.save(new Match("Home " + i, "Away " + i,
                    LocalDateTime.now().plusDays(i), 2.10, 3.40, 3.20, "SCHEDULED"));
        }

        driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/matches?date=all");
        var wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        By loadMore = By.xpath("//button[normalize-space()='Load more']");
        var firstPage = wait.until(ExpectedConditions.numberOfElementsToBe(MATCH_LINKS, 10))
                .stream().map(row -> row.getAttribute("href")).toList();

        wait.until(ExpectedConditions.elementToBeClickable(loadMore)).sendKeys(Keys.ENTER);

        var allMatches = wait.until(ExpectedConditions.numberOfElementsToBe(MATCH_LINKS, 11))
                .stream().map(row -> row.getAttribute("href")).toList();
        assertThat(allMatches).startsWith(firstPage.toArray(String[]::new)).doesNotHaveDuplicates();
        wait.until(ExpectedConditions.numberOfElementsToBe(loadMore, 0));
    }

    @Test
    void userCanSignInThroughLoginForm(ChromeDriver driver) {
        signInThroughForm(driver);
    }

    @Test
    void searchAndStatusFiltersSurviveLoadingMoreAndCanBeCleared(ChromeDriver driver) {
        for (int i = 1; i <= 11; i++) {
            matchRepository.save(new Match(i % 2 == 0 ? "Search United" : "Opponent " + i,
                    i % 2 == 0 ? "Opponent " + i : "Search United",
                    LocalDateTime.now().minusDays(i), 2.0, 3.0, 4.0, "FINISHED"));
        }
        matchRepository.save(new Match("Search United", "Future Opponent",
                LocalDateTime.now().plusDays(1), 2.0, 3.0, 4.0, "SCHEDULED"));
        driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/matches?date=all");
        var wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        By search = By.cssSelector("input[type='search']");
        By loadMore = By.xpath("//button[normalize-space()='Load more']");
        wait.until(ExpectedConditions.visibilityOfElementLocated(search)).sendKeys("sEaRcH uNiTeD");
        wait.until(ExpectedConditions.urlContains("q="));
        activateWithKeyboard(driver, wait, By.xpath("//button[normalize-space()='Finished']"));
        wait.until(ExpectedConditions.urlContains("status=finished"));
        wait.until(ExpectedConditions.numberOfElementsToBe(MATCH_LINKS, 10));
        wait.until(webDriver -> webDriver.findElements(MATCH_LINKS).stream()
                .allMatch(row -> row.getText().contains("FINISHED")));
        var firstPage = driver.findElements(MATCH_LINKS).stream().map(row -> row.getAttribute("href")).toList();

        wait.until(ExpectedConditions.elementToBeClickable(loadMore)).sendKeys(Keys.ENTER);

        var allMatches = wait.until(ExpectedConditions.numberOfElementsToBe(MATCH_LINKS, 11));
        assertThat(allMatches).extracting(row -> row.getAttribute("href"))
                .startsWith(firstPage.toArray(String[]::new)).doesNotHaveDuplicates();
        assertThat(allMatches).allSatisfy(row -> assertThat(row.getText()).contains("Search United", "FINISHED"));
        wait.until(ExpectedConditions.numberOfElementsToBe(loadMore, 0));

        driver.findElement(search).sendKeys(Keys.chord(Keys.CONTROL, "a"), "NoSuchTeam");
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.xpath("//p[normalize-space()='No matches available.']")));
        assertThat(driver.findElements(MATCH_LINKS)).isEmpty();
        activateWithKeyboard(driver, wait, By.xpath("//button[normalize-space()='Clear filters']"));
        wait.until(webDriver -> !webDriver.getCurrentUrl().contains("q=") && !webDriver.getCurrentUrl().contains("status="));
        wait.until(ExpectedConditions.numberOfElementsToBe(MATCH_LINKS, 10));
        assertThat(driver.findElement(search).getAttribute("value")).isEmpty();
        assertThat(driver.findElement(By.xpath("//button[normalize-space()='All']")).getAttribute("aria-pressed"))
                .isEqualTo("true");
    }

    @Test
    void registrationFormRejectsMinorAndAcceptsAdult(ChromeDriver driver) {
        driver.manage().window().setSize(new org.openqa.selenium.Dimension(1280, 900));
        driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/register");
        var wait = new WebDriverWait(driver, Duration.ofSeconds(30));
        String username = newRegistrationUsername();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("username"))).sendKeys(username);
        driver.findElement(By.id("email")).sendKeys(username + "@example.test");
        driver.findElement(By.id("password")).sendKeys("ValidPass1!");
        setBirthDate(driver, "2015-06-15");
        driver.findElement(By.cssSelector("form button[type='submit']")).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("#birthDate.is-invalid + .invalid-feedback")));
        assertThat(driver.findElement(By.cssSelector("#birthDate + .invalid-feedback")).getText())
                .contains("18 years old");

        setBirthDate(driver, "1990-06-15");
        driver.findElement(By.cssSelector("form button[type='submit']")).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.urlContains("/login?registered=1"));
    }

    @Test
    void reloadRestoresSessionAndInvalidCookieRedirectsToLogin(ChromeDriver driver) {
        signInThroughForm(driver);
        var wait = new WebDriverWait(driver, Duration.ofSeconds(30));
        activateWithKeyboard(driver, wait, By.cssSelector("a[aria-label='View profile of user@betsphere.com']"));
        wait.until(ExpectedConditions.urlContains("/profile"));
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.tagName("h1"), "My Profile"));
        driver.navigate().refresh();
        wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("a[aria-label='View profile of user@betsphere.com']")));
        assertThat(driver.getCurrentUrl()).endsWith("/profile");

        driver.manage().deleteCookieNamed("RefreshToken");
        driver.manage().addCookie(new org.openqa.selenium.Cookie("RefreshToken", "invalid"));
        driver.navigate().refresh();
        wait.until(ExpectedConditions.urlContains("/login?returnTo="));
    }

    @Test
    void logoutFromHeaderPreventsAccessToProfile(ChromeDriver driver) {
        signInThroughForm(driver);

        var wait = new WebDriverWait(driver, Duration.ofSeconds(30));
        By logoutButton = By.cssSelector("button.header-logout");
        activateWithKeyboard(driver, wait, logoutButton);
        wait.until(ExpectedConditions.numberOfElementsToBe(logoutButton, 0));
        wait.until(webDriver -> webDriver.manage().getCookieNamed("RefreshToken") == null);
        driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/profile");
        wait.until(ExpectedConditions.urlContains("/login?returnTo="));
    }

    @Test
    void homeShowsSportsFromTheCatalog(ChromeDriver driver) {
        driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/");
        var wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        var cards = wait.until(ExpectedConditions.visibilityOfAllElementsLocatedBy(By.cssSelector("a.sport-card")));

        assertThat(cards).extracting(card -> card.findElement(By.tagName("h3")).getText())
                .contains("Football", "Basketball", "Tennis");
    }

    @Test
    void openingSportFromHomeShowsItsCompetitions(ChromeDriver driver) {
        driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/");
        var wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        wait.until(ExpectedConditions.elementToBeClickable(
                By.xpath("//a[contains(@class,'sport-card')][h3='Football']"))).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.tagName("h1"), "Football"));
        var links = wait.until(ExpectedConditions.numberOfElementsToBe(
                By.cssSelector("a.sport-competition-card"), 3));

        assertThat(links).isNotEmpty().extracting(link -> link.findElement(By.tagName("strong")).getText())
                .containsExactlyInAnyOrder("Premier League", "La Liga", "Bundesliga");
    }

    @Test
    void sportsRailScrollsInANarrowViewport(ChromeDriver driver) {
        driver.manage().window().setSize(new org.openqa.selenium.Dimension(540, 900));
        driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/");
        var wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        var rail = wait.until(ExpectedConditions.presenceOfElementLocated(By.id("sport-rail")));
        var next = By.cssSelector("button[aria-label='Next sport']");
        var previous = By.cssSelector("button[aria-label='Previous sport']");

        wait.until(ExpectedConditions.elementToBeClickable(next)).sendKeys(Keys.ENTER);
        wait.until(webDriver -> !webDriver.findElement(next).isEnabled());
        assertThat((Number) driver.executeScript("return arguments[0].scrollLeft", rail))
                .satisfies(offset -> assertThat(offset.doubleValue()).isPositive());
        assertThat(driver.executeScript("return document.documentElement.scrollWidth <= window.innerWidth"))
                .isEqualTo(true);

        wait.until(ExpectedConditions.elementToBeClickable(previous)).sendKeys(Keys.ENTER);
        wait.until(webDriver -> !webDriver.findElement(previous).isEnabled());
    }

    @Test
    void openingCompetitionShowsItsScheduledMatch(ChromeDriver driver) {
        var competition = addCompetitionMatch();
        driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/sport/" + competition.getSport().getId());
        var wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("a[href='/competition/" + competition.getId() + "']"))).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.tagName("h1"), "La Liga"));
        activateWithKeyboard(driver, wait, By.xpath("//button[normalize-space()='All dates']"));

        var matches = wait.until(ExpectedConditions.numberOfElementsToBe(MATCH_LINKS, 1));
        assertThat(matches).allSatisfy(match -> assertThat(match.getText()).contains("Valencia", "Sevilla"));
    }

    @Test
    void openingMatchShowsBothTeamsAndHomeOdds(ChromeDriver driver) {
        var match = addMatchWithTeams();
        driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/matches?date=all");
        var wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("main a[href='/match/" + match.getId() + "']"))).sendKeys(Keys.ENTER);

        var titles = wait.until(ExpectedConditions.visibilityOfAllElementsLocatedBy(By.cssSelector(".match-team-title")));
        assertThat(titles).extracting(org.openqa.selenium.WebElement::getText)
                .containsExactly("Real Madrid", "Barcelona");
        assertThat(driver.findElement(By.cssSelector("button[aria-label='Odds 1 disabled']")).getText())
                .contains("2.10");
    }

    @Test
    void openingTeamFromCompetitionShowsItsProfile(ChromeDriver driver) {
        var competition = competitions.findAll().stream().filter(item -> "La Liga".equals(item.getName()))
                .findFirst().orElseThrow();
        var team = teams.findByName("Real Madrid").orElseThrow();
        driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/competition/" + competition.getId());
        var wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("a.team-link[href='/team/" + team.getId() + "']"))).sendKeys(Keys.ENTER);

        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.tagName("h1"), "Real Madrid"));
        assertThat(driver.findElement(By.tagName("main")).getText()).contains("Spain", "Season performance");
        assertThat(driver.findElement(By.cssSelector("a.back-link")).getAttribute("href"))
                .endsWith("/competition/" + competition.getId());
    }

    @Test
    void administratorCanOpenPanelAndListUsers(ChromeDriver driver) {
        String baseUrl = "http://127.0.0.1:" + FRONTEND_PORT;
        driver.get(baseUrl + "/admin");
        var wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        wait.until(ExpectedConditions.urlContains("/login?returnTo="));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("email"))).sendKeys("admin@betsphere.com");
        driver.findElement(By.id("password")).sendKeys("admin123");
        driver.findElement(By.cssSelector("form button[type='submit']")).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.urlToBe(baseUrl + "/admin"));
        wait.until(ExpectedConditions.elementToBeClickable(By.xpath("//button[@role='tab' and starts-with(normalize-space(), 'Users')]")))
                .sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.cssSelector("tbody"), "user@betsphere.com"));
    }

    @Test
    void regularUserCannotOpenAdminPanel(ChromeDriver driver) {
        signInThroughForm(driver);
        String baseUrl = "http://127.0.0.1:" + FRONTEND_PORT;
        driver.get(baseUrl + "/admin");
        var wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        wait.until(ExpectedConditions.urlToBe(baseUrl + "/"));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("a.sport-card")));
    }

    @Test
    void administratorCanCreateEditAndDeleteSport(ChromeDriver driver) {
        String baseUrl = "http://127.0.0.1:" + FRONTEND_PORT;
        driver.get(baseUrl + "/admin");
        var wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("email"))).sendKeys("admin@betsphere.com");
        driver.findElement(By.id("password")).sendKeys("admin123");
        driver.findElement(By.cssSelector("form button[type='submit']")).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.urlToBe(baseUrl + "/admin"));

        wait.until(ExpectedConditions.elementToBeClickable(By.xpath("//button[normalize-space()='New record']")))
                .sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("admin-name"))).sendKeys("Browser sport QA");
        saveAdminSport(wait);

        By created = By.xpath("//tbody/tr[td[normalize-space()='Browser sport QA']]");
        wait.until(ExpectedConditions.visibilityOfElementLocated(created))
                .findElement(By.xpath(".//button[normalize-space()='Edit']")).sendKeys(Keys.ENTER);
        var name = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("admin-name")));
        name.clear();
        name.sendKeys("Updated browser sport QA");
        saveAdminSport(wait);

        By updated = By.xpath("//tbody/tr[td[normalize-space()='Updated browser sport QA']]");
        wait.until(ExpectedConditions.visibilityOfElementLocated(updated))
                .findElement(By.xpath(".//button[normalize-space()='Delete']")).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector("[role='dialog'] button[type='submit']")))
                .sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.numberOfElementsToBe(updated, 0));
    }

    @Test
    void administratorCanCreateEditAndDeleteCompetition(ChromeDriver driver) {
        String baseUrl = "http://127.0.0.1:" + FRONTEND_PORT;
        driver.get(baseUrl + "/admin");
        var wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("email"))).sendKeys("admin@betsphere.com");
        driver.findElement(By.id("password")).sendKeys("admin123");
        driver.findElement(By.cssSelector("form button[type='submit']")).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.urlToBe(baseUrl + "/admin"));
        wait.until(ExpectedConditions.elementToBeClickable(
                By.xpath("//button[@role='tab' and starts-with(normalize-space(), 'Competitions')]"))).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.elementToBeClickable(By.xpath("//button[normalize-space()='New record']")))
                .sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("admin-name"))).sendKeys("Browser League QA");
        driver.findElement(By.id("admin-country")).sendKeys("Spain");
        new org.openqa.selenium.support.ui.Select(driver.findElement(By.id("admin-sportId")))
                .selectByVisibleText("Football");
        By submit = By.cssSelector("[aria-label='Competitions form'] button[type='submit']");
        wait.until(ExpectedConditions.elementToBeClickable(submit)).sendKeys(Keys.ENTER);

        By created = By.xpath("//tbody/tr[td[normalize-space()='Browser League QA']]");
        wait.until(ExpectedConditions.visibilityOfElementLocated(created))
                .findElement(By.xpath(".//button[normalize-space()='Edit']")).sendKeys(Keys.ENTER);
        var name = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("admin-name")));
        name.clear();
        name.sendKeys("Updated Browser League QA");
        wait.until(ExpectedConditions.elementToBeClickable(submit)).sendKeys(Keys.ENTER);

        By updated = By.xpath("//tbody/tr[td[normalize-space()='Updated Browser League QA']]");
        wait.until(ExpectedConditions.visibilityOfElementLocated(updated))
                .findElement(By.xpath(".//button[normalize-space()='Delete']")).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector("[role='dialog'] button[type='submit']")))
                .sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.numberOfElementsToBe(updated, 0));
    }

    @Test
    void administratorCanCreateEditAndDeleteTeam(ChromeDriver driver) {
        var wait = openAdminTab(driver, "Teams");
        openNewAdminRecord(wait);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("admin-name"))).sendKeys("Browser Team QA");
        driver.findElement(By.id("admin-country")).sendKeys("Spain");
        selectAdminOption(driver, "competitionId", "La Liga");
        saveAdminRecord(wait, "Teams");
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.cssSelector("[aria-label='Teams form']")));
        wait.until(ExpectedConditions.elementToBeClickable(By.xpath("//button[normalize-space()='Load more']")))
                .sendKeys(Keys.ENTER);

        By created = adminRow("Browser Team QA");
        openAdminRowAction(wait, created, "Edit");
        var name = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("admin-name")));
        name.clear();
        name.sendKeys("Updated Browser Team QA");
        saveAdminRecord(wait, "Teams");
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.cssSelector("[aria-label='Teams form']")));
        wait.until(ExpectedConditions.elementToBeClickable(By.xpath("//button[normalize-space()='Load more']")))
                .sendKeys(Keys.ENTER);

        deleteAdminRecord(wait, adminRow("Updated Browser Team QA"));
    }

    @Test
    void administratorCanManageFootballBasketballAndTennisScores(ChromeDriver driver) throws Exception {
        driver.manage().window().setSize(new org.openqa.selenium.Dimension(1280, 900));
        var football = createOperationsMatch("La Liga", "Real Madrid", "Barcelona", null);
        var basketball = createOperationsMatch("EuroLeague", "ALBA Berlin", "Olympiacos", null);
        var tennis = createOperationsMatch("ATP Tour", "Rafael Nadal", "Carlos Alcaraz", 5);
        var wait = openAdminTab(driver, "Matches");
        driver.findElement(By.cssSelector("a[href='/admin/matches']")).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("operations-query")));
        saveOperationsScreenshot(driver, "operations-desktop");
        driver.findElement(By.id("operations-query")).sendKeys("Barcelona");
        driver.findElement(By.xpath("//button[normalize-space()='Search']")).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector(".operations-event[href='/admin/matches/" + football.getId() + "']"))).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("next-match-status")));
        assertThat(driver.findElement(By.xpath("//button[normalize-space()='Save score']")).isEnabled()).isFalse();
        assertThat(driver.findElement(By.cssSelector(".operations-current-status")).getText()).contains("Scheduled");
        saveOperationsScreenshot(driver, "football-desktop");
        changeOperationsStatus(driver, wait, "PLAYING");
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.cssSelector(".operations-current-status"), "Live"));
        saveOperationsScreenshot(driver, "football-live-desktop");
        setOperationsInput(driver, "score-home", "2");
        setOperationsInput(driver, "score-away", "1");
        saveOperationsScore(driver, wait);
        changeOperationsStatus(driver, wait, "FINISHED");
        assertThat(matchRepository.findById(football.getId()).orElseThrow().getScore().homeTotal()).isEqualTo(2);
        var lastModification = By.cssSelector("[aria-label='Last modification']");
        wait.until(ExpectedConditions.textToBePresentInElementLocated(lastModification, "admin"));
        assertThat(driver.findElement(lastModification).findElement(By.tagName("time")).getAttribute("datetime")).endsWith("Z");
        saveOperationsScreenshot(driver, "football-last-modification-desktop");
        driver.findElement(By.cssSelector("a[href='/match/" + football.getId() + "']")).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("[aria-label='Score 2 – 1']")));

        driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/admin/matches/" + basketball.getId());
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("score-home")));
        changeOperationsStatus(driver, wait, "PLAYING");
        changeOperationsStatus(driver, wait, "FINISHED");
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.cssSelector("[role='alert']"), "requires a winner"));
        assertThat(matchRepository.findById(basketball.getId()).orElseThrow().getGameStatus()).isEqualTo("PLAYING");
        setOperationsInput(driver, "score-home", "82");
        setOperationsInput(driver, "score-away", "76");
        saveOperationsScore(driver, wait);
        changeOperationsStatus(driver, wait, "FINISHED");
        assertThat(matchRepository.findById(basketball.getId()).orElseThrow().getGameStatus()).isEqualTo("FINISHED");

        driver.manage().window().setSize(new org.openqa.selenium.Dimension(390, 844));
        driver.executeCdpCommand("Emulation.setDeviceMetricsOverride", java.util.Map.of(
                "width", 390, "height", 844, "deviceScaleFactor", 1, "mobile", true));
        driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/admin/matches/" + tennis.getId());
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("next-match-status")));
        changeOperationsStatus(driver, wait, "PLAYING");
        for (int i = 0; i < 3; i++) {
            setOperationsInput(driver, "set-home-" + i, "6");
            setOperationsInput(driver, "set-away-" + i, "4");
            driver.findElement(By.id("set-completed-" + i)).sendKeys(Keys.SPACE);
            if (i < 2) driver.findElement(By.xpath("//button[normalize-space()='Add set']")).sendKeys(Keys.ENTER);
        }
        saveOperationsScore(driver, wait);
        saveOperationsScreenshot(driver, "tennis-mobile");
        assertThat(((Number) driver.executeScript("return window.innerWidth")).intValue()).isEqualTo(390);
        assertThat((Boolean) driver.executeScript("return document.documentElement.scrollWidth <= window.innerWidth")).isTrue();
        var save = driver.findElement(By.xpath("//button[normalize-space()='Save score']"));
        driver.executeScript("arguments[0].focus()", save);
        save.sendKeys(Keys.TAB);
        driver.switchTo().activeElement().sendKeys(Keys.chord(Keys.SHIFT, Keys.TAB));
        assertThat(driver.switchTo().activeElement()).isEqualTo(save);
        assertThat((String) driver.executeScript("return getComputedStyle(arguments[0]).outlineStyle", save)).isNotEqualTo("none");
        changeOperationsStatus(driver, wait, "FINISHED");
        assertThat(matchRepository.findById(tennis.getId()).orElseThrow().getScore().homeSetsWon()).isEqualTo(3);
        wait.until(ExpectedConditions.textToBePresentInElementLocated(lastModification, "admin"));
        driver.executeScript("arguments[0].scrollIntoView({block: 'center', behavior: 'instant'})", driver.findElement(lastModification));
        saveOperationsScreenshot(driver, "tennis-last-modification-mobile");
        assertThat((Boolean) driver.executeScript("return document.documentElement.scrollWidth <= window.innerWidth")).isTrue();
        driver.findElement(By.cssSelector("a[href='/match/" + tennis.getId() + "']")).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("[aria-label='Score 3 – 0']")));
        assertThat(driver.findElements(By.cssSelector(".match-set-results li"))).hasSize(3);
        saveOperationsScreenshot(driver, "tennis-public-mobile");
    }

    private Match createOperationsMatch(String competitionName, String home, String away, Integer bestOfSets) {
        var competition = competitions.findAll().stream().filter(item -> competitionName.equals(item.getName())).findFirst().orElseThrow();
        var match = new Match(home, away, LocalDateTime.now().plusDays(1), 2.0, null, 2.0, "SCHEDULED");
        match.setCompetition(competition);
        match.setHomeTeamRef(teams.findAll().stream().filter(item -> home.equals(item.getName())).findFirst().orElseThrow());
        match.setAwayTeamRef(teams.findAll().stream().filter(item -> away.equals(item.getName())).findFirst().orElseThrow());
        match.setBestOfSets(bestOfSets);
        return matchRepository.save(match);
    }

    private void changeOperationsStatus(ChromeDriver driver, WebDriverWait wait, String status) {
        new org.openqa.selenium.support.ui.Select(wait.until(ExpectedConditions.elementToBeClickable(By.id("next-match-status")))).selectByValue(status);
        driver.findElement(By.xpath("//button[normalize-space()='Update status']")).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.or(
                ExpectedConditions.visibilityOfElementLocated(By.cssSelector("[role='alert']")),
                ExpectedConditions.textToBePresentInElementLocated(By.cssSelector("[role='status']"), "Match status updated.")));
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.xpath("//button[normalize-space()='Updating…']")));
    }

    private void setOperationsInput(ChromeDriver driver, String id, String value) {
        var input = new WebDriverWait(driver, Duration.ofSeconds(60)).until(ExpectedConditions.elementToBeClickable(By.id(id)));
        input.sendKeys(Keys.chord(Keys.CONTROL, "a"), value);
    }

    private void saveOperationsScore(ChromeDriver driver, WebDriverWait wait) {
        driver.findElement(By.xpath("//button[normalize-space()='Save score']")).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.cssSelector("[role='status']"), "Score saved."));
        wait.until(ExpectedConditions.elementToBeClickable(By.xpath("//button[normalize-space()='Save score']")));
    }

    private void saveOperationsScreenshot(ChromeDriver driver, String name) throws Exception {
        var directory = Path.of("target", "operations-screenshots");
        Files.createDirectories(directory);
        Files.write(directory.resolve(name + ".png"), driver.getScreenshotAs(org.openqa.selenium.OutputType.BYTES));
    }

    @Test
    void administratorCanCreateEditAndDeleteMatch(ChromeDriver driver) {
        var wait = openAdminTab(driver, "Matches");
        openNewAdminRecord(wait);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("admin-matchDate")));
        selectAdminOption(driver, "competitionId", "La Liga");
        selectAdminOption(driver, "homeTeamId", "Barcelona");
        selectAdminOption(driver, "awayTeamId", "Atletico Madrid");
        selectAdminOption(driver, "gameStatus", "Scheduled");
        driver.executeScript("arguments[0].value = arguments[1]",
                driver.findElement(By.id("admin-matchDate")), "2030-06-01T18:00");
        saveAdminRecord(wait, "Matches");

        By created = By.xpath("//tbody/tr[td[normalize-space()='Barcelona vs Atletico Madrid'] and td[contains(.,'SCHEDULED')]]");
        openAdminRowAction(wait, created, "Edit");
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("admin-gameStatus")));
        selectAdminOption(driver, "gameStatus", "Live");
        saveAdminRecord(wait, "Matches");

        By updated = By.xpath("//tbody/tr[td[normalize-space()='Barcelona vs Atletico Madrid'] and td[contains(.,'PLAYING')]]");
        deleteAdminRecord(wait, updated);
    }

    @Test
    void catalogImagesUploadedFromAdminAreVisibleAfterReload(ChromeDriver driver) throws Exception {
        Path image = Files.createTempFile("betsphere-catalog-logo-", ".png");
        String baseUrl = "http://127.0.0.1:" + FRONTEND_PORT;
        try {
            ImageIO.write(new BufferedImage(1, 1,
                    BufferedImage.TYPE_INT_RGB), "png", image.toFile());
            var wait = openAdminTab(driver, "Sports");
            uploadAndOpenCatalogImage(driver, wait, image, "Sports", "Football", "sport", ".sport-hero-logo");

            driver.get(baseUrl + "/admin");
            selectAdminTab(wait, "Competitions");
            uploadAndOpenCatalogImage(driver, wait, image, "Competitions", "La Liga",
                    "competition", "img.competition-emblem");

            driver.get(baseUrl + "/admin");
            selectAdminTab(wait, "Teams");
            uploadAndOpenCatalogImage(driver, wait, image, "Teams", "Barcelona",
                    "team", "img[alt='Barcelona logo']");
        } finally {
            Files.deleteIfExists(image);
        }
    }

    @Test
    void adminSeesWarningWhenTheSportIsSavedButItsImageIsRejected(ChromeDriver driver) throws Exception {
        Path file = Files.createTempFile("betsphere-invalid-logo-", ".txt");
        try {
            Files.writeString(file, "This file is not an image.");
            var wait = openAdminTab(driver, "Sports");
            openNewAdminRecord(wait);
            String sportName = "Image warning QA";
            wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("admin-name"))).sendKeys(sportName);
            driver.findElement(By.id("admin-image")).sendKeys(file.toString());
            saveAdminRecord(wait, "Sports");

            var notice = wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".alert-warning[role='status']")));
            assertThat(notice.getText()).contains("Data was saved, but the image could not be uploaded");
            wait.until(ExpectedConditions.visibilityOfElementLocated(adminRow(sportName)));
            deleteAdminRecord(wait, adminRow(sportName));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private void uploadAndOpenCatalogImage(ChromeDriver driver, WebDriverWait wait, Path image,
            String tab, String name, String route, String selector) {
        By row = adminRow(name);
        String id = wait.until(ExpectedConditions.visibilityOfElementLocated(row))
                .findElement(By.tagName("td")).getText();
        openAdminRowAction(wait, row, "Edit");
        wait.until(ExpectedConditions.presenceOfElementLocated(By.id("admin-image"))).sendKeys(image.toString());
        saveAdminRecord(wait, tab);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".alert-success[role='status']")));

        driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/" + route + "/" + id);
        String source = loadedImageSource(driver, wait, selector);
        driver.navigate().refresh();
        assertThat(loadedImageSource(driver, wait, selector)).isEqualTo(source).contains("/api/v1/images/");
    }

    private String loadedImageSource(ChromeDriver driver, WebDriverWait wait, String selector) {
        var image = wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(selector)));
        wait.until(webDriver -> Boolean.TRUE.equals(driver.executeScript(
                "return arguments[0].complete && arguments[0].naturalWidth > 0", image)));
        return image.getDomAttribute("src");
    }

    @Test
    void profileAndHistoryRequireSignIn(ChromeDriver driver) {
        String baseUrl = "http://127.0.0.1:" + FRONTEND_PORT;
        var wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        for (String route : java.util.List.of("/profile", "/history")) {
            driver.get(baseUrl + route);
            wait.until(ExpectedConditions.urlToBe(baseUrl + "/login?returnTo=%2F" + route.substring(1)));
            wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("email")));
        }
    }

    @Test
    void signedInUserCanOpenProfileAndViewEmptyHistory(ChromeDriver driver) {
        signInThroughForm(driver);
        String baseUrl = "http://127.0.0.1:" + FRONTEND_PORT;
        driver.get(baseUrl + "/profile");
        var wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.tagName("h1"), "My Profile"));
        assertThat(driver.findElement(By.tagName("main")).getText()).contains("user@betsphere.com", "€0.00");

        activateWithKeyboard(driver, wait, By.linkText("View my history"));
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.tagName("h1"), "History"));
        assertThat(driver.findElement(By.tagName("main")).getText()).contains("€0.00", "No activity to display yet");
    }

    @Test
    void profilePhotoSurvivesReload(ChromeDriver driver) throws Exception {
        Path photo = Files.createTempFile("betsphere-avatar-", ".png");
        try {
            ImageIO.write(new BufferedImage(1, 1,
                    java.awt.image.BufferedImage.TYPE_INT_RGB), "png", photo.toFile());
            signInThroughForm(driver);
            driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/profile");
            var wait = new WebDriverWait(driver, Duration.ofSeconds(60));
            wait.until(ExpectedConditions.presenceOfElementLocated(By.cssSelector("input[type='file']")))
                    .sendKeys(photo.toString());
            wait.until(ExpectedConditions.textToBePresentInElementLocated(
                    By.cssSelector("[role='status']"), "Profile photo updated."));
            String source = driver.findElement(By.cssSelector(".profile-avatar img")).getAttribute("src");
            driver.navigate().refresh();
            var avatar = wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".profile-avatar img")));
            wait.until(webDriver -> Boolean.TRUE.equals(driver.executeScript(
                    "return arguments[0].complete && arguments[0].naturalWidth > 0", avatar)));
            assertThat(avatar.getAttribute("src")).isEqualTo(source).contains("/api/v1/images/");
        } finally {
            Files.deleteIfExists(photo);
            var user = accountUsers.findByEmail("user@betsphere.com").orElseThrow();
            user.setAvatarUrl(null);
            accountUsers.save(user);
        }
    }

    private void activateWithKeyboard(ChromeDriver driver, WebDriverWait wait, By locator) {
        org.openqa.selenium.WebElement element = wait.until(ExpectedConditions.elementToBeClickable(locator));
        driver.executeScript("arguments[0].scrollIntoView({block: 'center', behavior: 'instant'}); arguments[0].focus({preventScroll: true});", element);
        wait.until(webDriver -> webDriver.switchTo().activeElement().equals(element));
        new org.openqa.selenium.interactions.Actions(driver).sendKeys(Keys.ENTER).perform();
    }

    private void setBirthDate(ChromeDriver driver, String date) {
        driver.executeScript("arguments[0].value = arguments[1];",
                driver.findElement(By.id("birthDate")), date);
    }

    private void saveAdminSport(WebDriverWait wait) {
        wait.until(ExpectedConditions.elementToBeClickable(
                By.xpath("//section[@aria-label='Sports form']//button[@type='submit']"))).sendKeys(Keys.ENTER);
    }

    private WebDriverWait openAdminTab(ChromeDriver driver, String tab) {
        String baseUrl = "http://127.0.0.1:" + FRONTEND_PORT;
        driver.get(baseUrl + "/admin");
        var wait = new WebDriverWait(driver, Duration.ofSeconds(60));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("email"))).sendKeys("admin@betsphere.com");
        driver.findElement(By.id("password")).sendKeys("admin123");
        driver.findElement(By.cssSelector("form button[type='submit']")).sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.urlToBe(baseUrl + "/admin"));
        selectAdminTab(wait, tab);
        return wait;
    }

    private void selectAdminTab(WebDriverWait wait, String tab) {
        wait.until(ExpectedConditions.elementToBeClickable(By.xpath(
                "//button[@role='tab' and starts-with(normalize-space(), '" + tab + "')]"))).sendKeys(Keys.ENTER);
    }

    private void openNewAdminRecord(WebDriverWait wait) {
        wait.until(ExpectedConditions.elementToBeClickable(By.xpath("//button[normalize-space()='New record']")))
                .sendKeys(Keys.ENTER);
    }

    private void selectAdminOption(ChromeDriver driver, String field, String option) {
        new org.openqa.selenium.support.ui.Select(driver.findElement(By.id("admin-" + field)))
                .selectByVisibleText(option);
    }

    private void saveAdminRecord(WebDriverWait wait, String tab) {
        wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("[aria-label='" + tab + " form'] button[type='submit']"))).sendKeys(Keys.ENTER);
    }

    private By adminRow(String label) {
        return By.xpath("//tbody/tr[td[normalize-space()='" + label + "']]");
    }

    private void openAdminRowAction(WebDriverWait wait, By row, String action) {
        wait.until(ExpectedConditions.visibilityOfElementLocated(row))
                .findElement(By.xpath(".//button[normalize-space()='" + action + "']")).sendKeys(Keys.ENTER);
    }

    private void deleteAdminRecord(WebDriverWait wait, By row) {
        openAdminRowAction(wait, row, "Delete");
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector("[role='dialog'] button[type='submit']")))
                .sendKeys(Keys.ENTER);
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.cssSelector("[role='dialog']")));
        wait.until(ExpectedConditions.numberOfElementsToBe(row, 0));
    }
}
