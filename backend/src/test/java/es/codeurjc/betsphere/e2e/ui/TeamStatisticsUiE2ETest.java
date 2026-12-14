package es.codeurjc.betsphere.e2e.ui;

import static org.assertj.core.api.Assertions.assertThat;
import java.time.Duration;
import java.time.LocalDateTime;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import es.codeurjc.betsphere.model.*;
import es.codeurjc.betsphere.service.MatchService;
import es.codeurjc.betsphere.repository.TeamStatisticsRepository;
import es.codeurjc.betsphere.support.BrowserTestSupport;
import io.github.bonigarcia.seljup.Arguments;

class TeamStatisticsUiE2ETest extends BrowserTestSupport {
    @Autowired MatchService domain;
    @Autowired PlatformTransactionManager transactions;
    @Autowired TeamStatisticsRepository summaries;

    @Test
    void filtersSavedStatisticsByCompetitionAndSeasonAndKeepsMatchComparisonScoped(
            @Arguments({"--headless=new"}) ChromeDriver driver) throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transactions);
        List<Long> matchIds = new ArrayList<>();
        long[] scope = tx.execute(status -> {
            Competition league = competitions.findAll().stream().filter(c -> "La Liga".equals(c.getName())).findFirst().orElseThrow();
            Team home = teams.findByName("Real Madrid").orElseThrow(), away = teams.findByName("Barcelona").orElseThrow();
            Competition cup = new Competition("Statistics test cup", "Spain", league.getSport(), null);
            cup.getTeams().addAll(List.of(home, away)); competitions.save(cup);
            User author = new User(); author.setId(1L); author.setUsername("statistics-ui-admin");
            for (int index = 0; index < 3; index++) {
                Match match = new Match("Real Madrid", "Barcelona", LocalDateTime.now().minusDays(1), null, null, null, "FINISHED");
                match.setHomeTeamRef(home); match.setAwayTeamRef(away); match.setCompetition(index == 2 ? cup : league);
                match.setSeason(index == 1 ? 2025 : 2026); match.setScore(MatchScore.totals(index == 0 ? 3 : index == 1 ? 5 : 7, 1));
                matchIds.add(domain.create(match, author).getId());
            }
            return new long[] {home.getId(), cup.getId()};
        });
        try {
            driver.manage().window().setSize(new org.openqa.selenium.Dimension(1280, 900));
            driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/team/" + scope[0]);
            WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(60));
            By goals = By.xpath("//span[normalize-space()='Goals for']/preceding-sibling::strong");
            wait.until(d -> "3".equals(d.findElement(goals).getText()));
            String competitionId = driver.findElement(By.xpath("//label[normalize-space()='Competition']")).getDomAttribute("for");
            String seasonId = driver.findElement(By.xpath("//label[normalize-space()='Season']")).getDomAttribute("for");
            new Select(driver.findElement(By.id(seasonId))).selectByValue("2025");
            wait.until(d -> "5".equals(d.findElement(goals).getText()));
            new Select(driver.findElement(By.id(competitionId))).selectByValue(Long.toString(scope[1]));
            wait.until(d -> "7".equals(d.findElement(goals).getText()));
            assertThat(driver.getCurrentUrl()).contains("competitionId=" + scope[1], "season=2026");
            driver.navigate().refresh();
            wait.until(d -> "7".equals(d.findElement(goals).getText()));
            driver.navigate().back();
            wait.until(d -> "5".equals(d.findElement(goals).getText()));
            assertThat(driver.getCurrentUrl()).contains("season=2025");
            driver.navigate().forward();
            wait.until(d -> "7".equals(d.findElement(goals).getText()));
            assertThat(new Select(driver.findElement(By.id(seasonId))).getFirstSelectedOption().getAttribute("value")).isEqualTo("2026");
            driver.findElement(By.id(competitionId)).sendKeys(Keys.TAB);
            assertThat(driver.switchTo().activeElement().getDomAttribute("id")).isEqualTo(seasonId);
            screenshot(driver, "statistics-team-desktop");
            driver.executeCdpCommand("Emulation.setDeviceMetricsOverride", java.util.Map.of("width", 400, "height", 900, "deviceScaleFactor", 1, "mobile", false));
            assertThat(((Number) driver.executeScript("return document.documentElement.scrollWidth <= innerWidth ? 1 : 0")).intValue()).isEqualTo(1);
            screenshot(driver, "statistics-team-mobile");
            driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/match/" + matchIds.getFirst());
            wait.until(d -> !d.findElements(By.xpath("//button[normalize-space()='Goals for']")).isEmpty());
            driver.findElement(By.xpath("//button[normalize-space()='Goals for']")).sendKeys(Keys.ENTER);
            assertThat(driver.findElement(By.cssSelector("progress[aria-label='Real Madrid']")).getAttribute("value")).isEqualTo("3");
            assertThat(driver.findElement(By.cssSelector(".comparison-panel")).getText()).contains("La Liga", "2026/27");
            assertThat(((Number) driver.executeScript("return document.documentElement.scrollWidth <= innerWidth ? 1 : 0")).intValue()).isEqualTo(1);
            screenshot(driver, "statistics-match-mobile");
        } finally {
            tx.executeWithoutResult(status -> {
                matchIds.forEach(domain::delete);
                summaries.deleteByCompetitionId(scope[1]); summaries.flush();
                competitions.deleteById(scope[1]);
            });
        }
    }
    private void screenshot(ChromeDriver driver, String name) throws Exception {
        Path directory = Path.of("target", "operations-screenshots"); Files.createDirectories(directory);
        Files.write(directory.resolve(name + ".png"), driver.getScreenshotAs(OutputType.BYTES));
    }

    @Test
    void administratorBackfillsSavedResultsWithoutImportingOrAssigningUnknownSeasons(
            @Arguments({"--headless=new"}) ChromeDriver driver) throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transactions);
        List<Long> matchIds = new ArrayList<>();
        long[] scope = tx.execute(status -> {
            Competition league = competitions.findAll().stream().filter(c -> "La Liga".equals(c.getName())).findFirst().orElseThrow();
            Team home = teams.findByName("Real Madrid").orElseThrow(), away = teams.findByName("Barcelona").orElseThrow();
            Competition cup = new Competition("Backfill test cup", "Spain", league.getSport(), null);
            cup.getTeams().addAll(List.of(home, away)); competitions.save(cup);
            for (int index = 0; index < 3; index++) {
                Match match = new Match("Real Madrid", "Barcelona", LocalDateTime.now().minusDays(1), null, null, null, "FINISHED");
                match.setHomeTeamRef(home); match.setAwayTeamRef(away); match.setCompetition(cup);
                match.setSeason(index == 2 ? null : Integer.valueOf(index == 0 ? 2026 : 2025));
                match.setScore(MatchScore.totals(index == 0 ? 3 : 9, 1));
                matchIds.add(matchRepository.save(match).getId());
            }
            return new long[] {home.getId(), cup.getId()};
        });
        try {
            driver.manage().window().setSize(new org.openqa.selenium.Dimension(1280, 900));
            driver.get("http://127.0.0.1:" + FRONTEND_PORT + "/admin/statistics?competitionId=" + scope[1] + "&season=2026");
            WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(60));
            wait.until(d -> !d.findElements(By.id("email")).isEmpty());
            driver.findElement(By.id("email")).sendKeys("admin@betsphere.com");
            driver.findElement(By.id("password")).sendKeys("admin123");
            driver.findElement(By.cssSelector("form button[type='submit']")).click();
            By button = By.xpath("//button[normalize-space()='Backfill statistics']");
            wait.until(d -> !d.findElements(button).isEmpty());
            assertThat(new Select(driver.findElement(By.id("backfill-season"))).getOptions()).hasSize(2);
            driver.findElement(By.id("backfill-season")).sendKeys(Keys.TAB);
            assertThat(driver.switchTo().activeElement().getText()).isEqualTo("Backfill statistics");
            driver.switchTo().activeElement().sendKeys(Keys.ENTER);
            wait.until(d -> d.findElement(By.tagName("main")).getText().contains("Backfill completed. 1 saved matches processed."));
            screenshot(driver, "statistics-backfill-desktop");
            driver.executeCdpCommand("Emulation.setDeviceMetricsOverride", java.util.Map.of("width", 400, "height", 900, "deviceScaleFactor", 1, "mobile", false));
            assertThat(((Number) driver.executeScript("return document.documentElement.scrollWidth <= innerWidth ? 1 : 0")).intValue()).isEqualTo(1);
            screenshot(driver, "statistics-backfill-mobile");
            driver.findElement(button).click();
            wait.until(d -> d.findElement(By.tagName("main")).getText().contains("Backfill completed. 1 saved matches processed."));
            Long goals = tx.execute(status -> summaries.findByTeamIdAndCompetitionIdAndSeason(scope[0], scope[1], 2026).orElseThrow().getGoalsFor());
            Integer unknownSeason = tx.execute(status -> matchRepository.findById(matchIds.get(2)).orElseThrow().getSeason());
            assertThat(goals).isEqualTo(3L);
            assertThat(unknownSeason).isNull();
        } finally {
            tx.executeWithoutResult(status -> {
                matchIds.forEach(domain::delete);
                summaries.deleteByCompetitionId(scope[1]); summaries.flush(); competitions.deleteById(scope[1]);
            });
        }
    }
}
