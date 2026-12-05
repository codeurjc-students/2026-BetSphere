package es.codeurjc.betsphere.e2e.api;

import static es.codeurjc.betsphere.support.AuthApiTestSupport.withCsrf;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import es.codeurjc.betsphere.security.jwt.LoginRequest;
import es.codeurjc.betsphere.support.MysqlTestConfiguration;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {"server.port=0", "server.ssl.enabled=false"})
@Import(MysqlTestConfiguration.class)
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
class MatchLifecycleApiE2ETest {

    @LocalServerPort
    private int port;

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.test.web.servlet.MockMvc mvc;

    @org.springframework.beans.factory.annotation.Autowired
    private es.codeurjc.betsphere.repository.MatchRepository matches;

    @Test
    void retainedNamesRemainAvailableWhenLegacyReferencesAndScoreAreMissing() {
        var fixture = matches.save(new es.codeurjc.betsphere.model.Match("Legacy Home", "Legacy Away",
                java.time.LocalDateTime.now(), 2.0, null, 2.0, "SCHEDULED"));
        try {
            given().port(port).get("/api/v1/matches/{id}", fixture.getId()).then().statusCode(200)
                    .body("homeTeam", nullValue()).body("awayTeam", nullValue()).body("competition", nullValue())
                    .body("homeTeamName", equalTo("Legacy Home")).body("awayTeamName", equalTo("Legacy Away"))
                    .body("score", nullValue()).body("lastModifiedAt", nullValue());
        } finally {
            matches.deleteById(fixture.getId());
        }
    }

    @Test
    void directMatchOperationsNavigationReachesTheSpaShellWithoutABearerHeader() throws Exception {
        for (String path : List.of("/admin/matches", "/admin/matches/42")) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl("/index.html"));
        }
    }

    @org.springframework.beans.factory.annotation.Autowired
    private es.codeurjc.betsphere.repository.UserRepository users;
    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    private Map<String, Object> administrativeDetail(String token, int id) {
        return given().port(port).auth().oauth2(token).get("/api/v1/matches/{id}", id).then()
                .statusCode(200).extract().as(new io.restassured.common.mapper.TypeRef<Map<String, Object>>() {});
    }

    @Test
    void lastModificationUsesTheAuthenticatedAuthorAndSurvivesRejectedOrRepeatedChanges() {
        String admin = token("admin@betsphere.com", "admin123");
        var second = users.save(new es.codeurjc.betsphere.model.User("second_admin", "second-admin@betsphere.test",
                passwordEncoder.encode("admin123"), List.of("ROLE_ADMIN"), java.time.LocalDate.of(1990, 1, 1)));
        int id = createMatch(admin, "La Liga", Map.of());
        try {
            var created = administrativeDetail(admin, id);
            org.assertj.core.api.Assertions.assertThat(created.get("lastModifiedBy")).isEqualTo("admin");
            String createdAt = (String) created.get("lastModifiedAt");
            org.assertj.core.api.Assertions.assertThat(createdAt).isNotNull();
            put(admin, id, "score", Map.of("score", Map.of("homeTotal", 1, "awayTotal", 0))).statusCode(422);
            org.assertj.core.api.Assertions.assertThat(administrativeDetail(admin, id).get("lastModifiedAt")).isEqualTo(createdAt);
            String otherAdmin = token(second.getEmail(), "admin123");
            put(otherAdmin, id, "status", Map.of("gameStatus", "PLAYING", "lastModifiedBy", "Impostor",
                    "lastModifiedById", 999, "lastModifiedAt", "1900-01-01T00:00:00")).statusCode(200);
            var started = administrativeDetail(admin, id);
            org.assertj.core.api.Assertions.assertThat(started.get("lastModifiedBy")).isEqualTo("second_admin");
            org.assertj.core.api.Assertions.assertThat(java.time.LocalDateTime.parse((String) started.get("lastModifiedAt")))
                    .isAfterOrEqualTo(java.time.LocalDateTime.parse(createdAt));
            put(admin, id, "score", Map.of("score", Map.of("homeTotal", 2, "awayTotal", 1))).statusCode(200);
            var scored = administrativeDetail(admin, id);
            org.assertj.core.api.Assertions.assertThat(scored.get("lastModifiedBy")).isEqualTo("admin");
            put(otherAdmin, id, "score", Map.of("score", Map.of("homeTotal", 2, "awayTotal", 1))).statusCode(200);
            org.assertj.core.api.Assertions.assertThat(administrativeDetail(admin, id)).isEqualTo(scored);
            put(admin, id, "status", Map.of("gameStatus", "FINISHED")).statusCode(200);
            var closed = administrativeDetail(admin, id);
            put(otherAdmin, id, "status", Map.of("gameStatus", "FINISHED")).statusCode(200);
            put(otherAdmin, id, "status", Map.of("gameStatus", "PLAYING")).statusCode(422);
            org.assertj.core.api.Assertions.assertThat(administrativeDetail(admin, id)).isEqualTo(closed);
            var payload = given().port(port).queryParam("size", 10000).get("/api/v1/matches/").then()
                    .extract().<Map<String, Object>>path("content.find { it.id == " + id + " }");
            payload.put("homeOdds", 3.5);
            payload.put("lastModifiedBy", "Impostor");
            payload.put("lastModifiedAt", "1900-01-01T00:00:00");
            withCsrf(port).auth().oauth2(otherAdmin).contentType(ContentType.JSON).body(payload)
                    .put("/api/v1/matches/{id}", id).then().statusCode(200);
            var edited = administrativeDetail(admin, id);
            org.assertj.core.api.Assertions.assertThat(edited.get("lastModifiedBy")).isEqualTo("second_admin");
            org.assertj.core.api.Assertions.assertThat(java.time.LocalDateTime.parse((String) edited.get("lastModifiedAt")))
                    .isAfter(java.time.LocalDateTime.now(java.time.ZoneOffset.UTC).minusMinutes(5));
            withCsrf(port).auth().oauth2(admin).contentType(ContentType.JSON).body(payload)
                    .put("/api/v1/matches/{id}", id).then().statusCode(200);
            org.assertj.core.api.Assertions.assertThat(administrativeDetail(admin, id)).isEqualTo(edited);
            given().port(port).get("/api/v1/matches/{id}", id).then().statusCode(200)
                    .body("lastModifiedBy", nullValue()).body("lastModifiedAt", nullValue());
            given().port(port).auth().oauth2(token("user@betsphere.com", "user123"))
                    .get("/api/v1/matches/{id}", id).then().statusCode(200)
                    .body("lastModifiedBy", nullValue()).body("lastModifiedAt", nullValue());
        } finally {
            delete(admin, id);
            users.deleteById(second.getId());
        }
    }

    @Test
    void administratorsCanConfigureASportAndCompetitionWithoutNamingRulesInCode() {
        String admin = token("admin@betsphere.com", "admin123");
        int sportId = withCsrf(port).auth().oauth2(admin).contentType(ContentType.JSON)
                .body(Map.of("name", "API Tennis QA"))
                .post("/api/v1/sports/").then().statusCode(201)
                .body("scoreRule", nullValue()).extract().path("id");
        try {
            int competitionId = withCsrf(port).auth().oauth2(admin).contentType(ContentType.JSON)
                    .body(Map.of("name", "API Tournament QA", "sportId", sportId))
                    .post("/api/v1/competitions/").then().statusCode(201)
                    .extract().path("id");
            try {
                withCsrf(port).auth().oauth2(admin).contentType(ContentType.JSON)
                        .body(Map.of("name", "API Tennis QA", "scoreRule", "TENNIS"))
                        .put("/api/v1/sports/{id}", sportId).then().statusCode(200);
                withCsrf(port).auth().oauth2(admin).contentType(ContentType.JSON)
                        .body(Map.of("name", "API Tournament QA", "sportId", sportId, "defaultBestOfSets", 5))
                        .put("/api/v1/competitions/{id}", competitionId).then().statusCode(200);
                given().port(port).get("/api/v1/competitions/{id}", competitionId).then()
                        .statusCode(200).body("sport.scoreRule", equalTo("TENNIS"))
                        .body("defaultBestOfSets", equalTo(5));
                withCsrf(port).auth().oauth2(admin).contentType(ContentType.JSON)
                        .body(Map.of("name", "API Tournament QA", "sportId", sportId, "defaultBestOfSets", 3))
                        .put("/api/v1/competitions/{id}", competitionId).then().statusCode(200)
                        .body("defaultBestOfSets", equalTo(3));
            } finally {
                withCsrf(port).auth().oauth2(admin).delete("/api/v1/competitions/{id}", competitionId)
                        .then().statusCode(204);
            }
        } finally {
            withCsrf(port).auth().oauth2(admin).delete("/api/v1/sports/{id}", sportId)
                    .then().statusCode(204);
        }
    }

    @Test
    void footballScoreAndFinishArePublicAndRepeatedFinishKeepsTheTimestamp() {
        String admin = token("admin@betsphere.com", "admin123");
        int id = createMatch(admin, "La Liga", Map.of());
        try {
            put(admin, id, "status", Map.of("gameStatus", "LIVE")).statusCode(200);
            put(admin, id, "status", Map.of("gameStatus", "PLAYING"))
                    .statusCode(200).body("score.homeTotal", equalTo(0));
            put(admin, id, "score", Map.of("score", Map.of("homeTotal", 2, "awayTotal", 1)))
                    .statusCode(200).body("score.awayTotal", equalTo(1));
            String finishedAt = put(admin, id, "status", Map.of("gameStatus", "FINISHED"))
                    .statusCode(200).body("finishedAt", notNullValue()).extract().path("finishedAt");
            put(admin, id, "status", Map.of("gameStatus", "FINISHED"))
                    .statusCode(200).body("finishedAt", equalTo(finishedAt));
            given().port(port).get("/api/v1/matches/{id}", id).then().statusCode(200)
                    .body("gameStatus", equalTo("FINISHED"))
                    .body("score.homeTotal", equalTo(2))
                    .body("scoreRule", equalTo("FOOTBALL"));
            put(admin, id, "status", Map.of("gameStatus", "PLAYING")).statusCode(422);
        } finally {
            delete(admin, id);
        }
    }

    @Test
    void invalidBasketballFinishRollsBackAndPostponementCanBeRescheduled() {
        String admin = token("admin@betsphere.com", "admin123");
        int id = createMatch(admin, "EuroLeague", Map.of());
        try {
            put(admin, id, "status", Map.of("gameStatus", "FINISHED")).statusCode(422);
            put(admin, id, "status", Map.of("gameStatus", "POSTPONED")).statusCode(200);
            put(admin, id, "status", Map.of("gameStatus", "SCHEDULED")).statusCode(200);
            put(admin, id, "status", Map.of("gameStatus", "PLAYING")).statusCode(200);
            put(admin, id, "status", Map.of("gameStatus", "FINISHED")).statusCode(422);
            given().port(port).get("/api/v1/matches/{id}", id).then()
                    .body("gameStatus", equalTo("PLAYING")).body("finishedAt", nullValue());
            put(admin, id, "score", Map.of("score", Map.of("homeTotal", 82, "awayTotal", 76)))
                    .statusCode(200);
            put(admin, id, "status", Map.of("gameStatus", "FINISHED")).statusCode(200);
        } finally {
            delete(admin, id);
        }
    }

    @Test
    void bestOfFiveRequiresThreeSetsAndRejectsFormatChangesAfterScoringStarts() {
        String admin = token("admin@betsphere.com", "admin123");
        int id = createMatch(admin, "ATP Tour", Map.of("bestOfSets", 5));
        var winningSet = Map.of("homeGames", 6, "awayGames", 4, "completed", true);
        try {
            put(admin, id, "status", Map.of("gameStatus", "PLAYING")).statusCode(200)
                    .body("bestOfSets", equalTo(5)).body("score.sets[0].homeGames", equalTo(0));
            put(admin, id, "score", Map.of("score", Map.of("sets", List.of(winningSet, winningSet))))
                    .statusCode(200);
            put(admin, id, "status", Map.of("gameStatus", "FINISHED")).statusCode(422);
            put(admin, id, "score", Map.of("bestOfSets", 3,
                    "score", Map.of("sets", List.of(winningSet, winningSet)))).statusCode(422);
            put(admin, id, "score", Map.of("score", Map.of("sets", List.of(winningSet, winningSet, winningSet))))
                    .statusCode(200);
            put(admin, id, "status", Map.of("gameStatus", "FINISHED")).statusCode(200);
        } finally {
            delete(admin, id);
        }
    }

    @Test
    void rejectsInvalidInputAndUnauthorizedChangesAndKeepsCancelledMatchClosed() {
        String admin = token("admin@betsphere.com", "admin123");
        String user = token("user@betsphere.com", "user123");
        int id = createMatch(admin, "La Liga", Map.of());
        try {
            put(user, id, "status", Map.of("gameStatus", "PLAYING")).statusCode(403);
            put(user, id, "score", Map.of("score", Map.of("homeTotal", 1, "awayTotal", 0)))
                    .statusCode(403);
            withCsrf(port).contentType(ContentType.JSON).body(Map.of("gameStatus", "PLAYING"))
                    .put("/api/v1/matches/{id}/status", id).then().statusCode(401);
            put(admin, id, "status", Map.of("gameStatus", "UNKNOWN")).statusCode(422);
            put(admin, id, "score", Map.of("score", Map.of("homeTotal", 1, "awayTotal", 0)))
                    .statusCode(422);
            put(admin, id, "status", Map.of()).statusCode(422);
            put(admin, id, "score", Map.of()).statusCode(422);
            put(admin, id, "score", Map.of("score", Map.of("homeTotal", -1, "awayTotal", 0)))
                    .statusCode(422);
            put(admin, Integer.MAX_VALUE, "status", Map.of("gameStatus", "PLAYING")).statusCode(404);
            put(admin, Integer.MAX_VALUE, "score", Map.of("score", Map.of("homeTotal", 1, "awayTotal", 0)))
                    .statusCode(404);
            put(admin, id, "status", Map.of("gameStatus", "CANCELLED")).statusCode(200);
            put(admin, id, "status", Map.of("gameStatus", "PLAYING")).statusCode(422);
            put(admin, id, "score", Map.of("score", Map.of("homeTotal", 1, "awayTotal", 0)))
                    .statusCode(422);
        } finally {
            delete(admin, id);
        }
    }

    private int createMatch(String admin, String competitionName, Map<String, Object> extra) {
        var competition = given().port(port).get("/api/v1/competitions/").then().statusCode(200)
                .extract().<Map<String, Object>>path("content.find { it.name == '" + competitionName + "' }");
        var teams = (List<?>) competition.get("teams");
        var payload = new java.util.HashMap<String, Object>(Map.of(
                "competitionId", competition.get("id"),
                "homeTeamId", ((Map<?, ?>) teams.get(0)).get("id"),
                "awayTeamId", ((Map<?, ?>) teams.get(1)).get("id"),
                "matchDate", "2030-06-01T18:00:00", "gameStatus", "SCHEDULED"));
        payload.putAll(extra);
        return withCsrf(port).auth().oauth2(admin).contentType(ContentType.JSON).body(payload)
                .post("/api/v1/matches/").then().statusCode(201).extract().path("id");
    }

    private ValidatableResponse put(String token, int id, String resource, Object body) {
        return withCsrf(port).auth().oauth2(token).contentType(ContentType.JSON).body(body)
                .put("/api/v1/matches/{id}/{resource}", id, resource).then();
    }

    private void delete(String token, int id) {
        withCsrf(port).auth().oauth2(token).delete("/api/v1/matches/{id}", id).then().statusCode(204);
    }

    private String token(String email, String password) {
        return withCsrf(port).contentType(ContentType.JSON).body(new LoginRequest(email, password))
                .post("/api/v1/auth/login").then().statusCode(200).extract().path("accessToken");
    }
}
