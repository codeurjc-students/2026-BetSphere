package es.codeurjc.betsphere.e2e.api;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;

import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.repository.MatchRepository;
import io.restassured.http.ContentType;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
    "server.port=0",
    "server.ssl.enabled=false"
})
class MatchApiE2ETest {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> mysqlContainer = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("betsphere_test")
            .withUsername("test")
            .withPassword("test");

    @LocalServerPort
    private int port;

    @Autowired
    private MatchRepository matchRepository;

    @BeforeEach
    void setUp() {
        matchRepository.deleteAll(); 
    }

    @Test
    void shouldReturnMatchesThroughHttp() {

        Match realMadrid = new Match("Real Madrid", "Barcelona", LocalDateTime.now(), 2.10, 3.40, 3.20, "SCHEDULED");
        matchRepository.save(realMadrid);

        given()
                .port(port)
        .when()
                .get("/api/v1/matches/") 
        .then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body("content.size()", equalTo(1))
                .body("content[0].homeTeam", equalTo("Real Madrid"))
                .body("content[0].awayTeam", equalTo("Barcelona"));
    }

    @Test
    void returnsOnlySecondPageThroughHttp() {
        matchRepository.save(new Match("Liverpool", "Chelsea", LocalDateTime.now(), 2.0, 3.0, 4.0, "SCHEDULED"));
        matchRepository.save(new Match("Arsenal", "Everton", LocalDateTime.now(), 2.0, 3.0, 4.0, "SCHEDULED"));

        given().port(port).queryParam("page", 1).queryParam("size", 1).queryParam("sort", "id,asc")
                .get("/api/v1/matches/")
                .then().statusCode(200)
                .body("number", equalTo(1))
                .body("content.size()", equalTo(1))
                .body("content[0].homeTeam", equalTo("Arsenal"))
                .body("last", equalTo(true));
    }

    @Test
    void filtersCalendarDayBeforePaginationAndExcludesTheNextMidnight() {
        LocalDateTime start = LocalDateTime.of(2040, 2, 29, 0, 0);
        matchRepository.save(new Match("Chelsea", "Before", start.minusSeconds(1), 2.0, 3.0, 4.0, "FINISHED"));
        matchRepository.save(new Match("Chelsea", "Opening", start, 2.0, 3.0, 4.0, "FINISHED"));
        matchRepository.save(new Match("Last", "Chelsea", start.plusDays(1).minusSeconds(1), 2.0, 3.0, 4.0, "FINISHED"));
        matchRepository.save(new Match("Chelsea", "After", start.plusDays(1), 2.0, 3.0, 4.0, "FINISHED"));
        matchRepository.save(new Match("Chelsea", "Scheduled", start.plusHours(12), 2.0, 3.0, 4.0, "SCHEDULED"));
        given().port(port).queryParam("date", "2040-02-29").queryParam("q", "chelsea").queryParam("status", "FINISHED")
                .queryParam("page", 1).queryParam("size", 1).queryParam("sort", "id,asc")
                .get("/api/v1/matches/").then().statusCode(200).body("totalElements", equalTo(2))
                .body("content.size()", equalTo(1)).body("content[0].homeTeam", equalTo("Last"));
        given().port(port).queryParam("date", "2040-02-29").get("/api/v1/matches/").then().statusCode(200)
                .body("totalElements", equalTo(3));
        given().port(port).get("/api/v1/matches/").then().statusCode(200).body("totalElements", equalTo(5));
    }

    @Test
    void rejectsMalformedCalendarDatesThroughHttp() {
        given().port(port).queryParam("date", "2040-02-30").get("/api/v1/matches/").then().statusCode(400)
                .body("error", equalTo("Invalid date. Use YYYY-MM-DD."));
        given().port(port).queryParam("date", "yesterday").get("/api/v1/matches/").then().statusCode(400);
    }

    @Test
    void searchesByEitherTeamAndStatusBeforePaginating() {
        LocalDateTime now = LocalDateTime.now();
        matchRepository.save(new Match("Arsenal", "Everton", now, 2.0, 3.0, 4.0, "FINISHED"));
        matchRepository.save(new Match("Liverpool", "Chelsea", now, 2.0, 3.0, 4.0, "SCHEDULED"));
        matchRepository.save(new Match("Chelsea", "Tottenham", now, 2.0, 3.0, 4.0, "FINISHED"));
        matchRepository.save(new Match("Newcastle", "Chelsea", now, 2.0, 3.0, 4.0, "FINISHED"));

        given().port(port).queryParam("q", " cHeLsEa ").queryParam("status", "FINISHED")
                .queryParam("page", 1).queryParam("size", 1).queryParam("sort", "id,asc")
                .get("/api/v1/matches/")
                .then().statusCode(200)
                .body("totalElements", equalTo(2))
                .body("content.size()", equalTo(1))
                .body("content[0].homeTeam", equalTo("Newcastle"))
                .body("content[0].awayTeam", equalTo("Chelsea"));
    }
}
