package qa;

import io.restassured.builder.RequestSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

import java.util.Map;

import static io.restassured.RestAssured.given;

/** One method for each endpoint, so tests contain no addresses. */
final class RulesApi {
    private RulesApi() {}

    private static io.restassured.specification.RequestSpecification request() {
        return given().spec(new RequestSpecBuilder().setBaseUri(Environment.baseUrl()).setContentType(ContentType.JSON).build());
    }

    static Response save(String ruleSet, Object definition) {
        return request().body(definition).post("/api/rule-sets/{name}/versions", ruleSet);
    }

    static Response publish(String ruleSet, int version) {
        return request().post("/api/rule-sets/{name}/versions/{version}/publish", ruleSet, version);
    }

    static Response tryVersion(String ruleSet, int version, Map<String, Object> facts) {
        return request().body(facts).post("/api/rule-sets/{name}/versions/{version}/test", ruleSet, version);
    }

    static Response versions(String ruleSet) { return request().get("/api/rule-sets/{name}/versions", ruleSet); }

    static Response decide(String requestId, String ruleSet, Map<String, Object> facts) {
        return request().body(Map.of("requestId", requestId, "ruleSet", ruleSet, "facts", facts)).post("/api/decisions");
    }

    /** Saves and publishes a definition, and returns its version number. */
    static int saveAndPublish(String ruleSet, Object definition) {
        int version = save(ruleSet, definition).then().statusCode(201).extract().path("version");
        publish(ruleSet, version).then().statusCode(200);
        return version;
    }
}
