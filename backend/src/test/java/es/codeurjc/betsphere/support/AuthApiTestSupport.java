package es.codeurjc.betsphere.support;

import static io.restassured.RestAssured.given;

import io.restassured.specification.RequestSpecification;

public final class AuthApiTestSupport {

    private AuthApiTestSupport() {}

    public static RequestSpecification withCsrf(int port) {
        var response = given().port(port).get("/api/v1/auth/csrf").then().statusCode(200).extract();
        return given().port(port)
                .cookie("XSRF-TOKEN", response.cookie("XSRF-TOKEN"))
                .header(response.<String>path("headerName"), response.<String>path("token"));
    }
}
