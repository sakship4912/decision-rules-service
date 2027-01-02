package qa;

import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.hamcrest.Matchers.*;
import static org.testng.Assert.assertEquals;

public class DecisionApiTest {
    private final ThreadLocal<String> ruleSet = new ThreadLocal<>();

    @BeforeMethod(alwaysRun = true)
    public void createName() { ruleSet.set(TestData.newName()); }

    @AfterMethod(alwaysRun = true)
    public void removeData() throws Exception { TestData.remove(ruleSet.get()); }

    /** Rows come from a file, so a new case needs no code. */
    @DataProvider(parallel = true)
    public Object[][] boundaries() throws Exception {
        try (var reader = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(getClass().getResourceAsStream("/data/boundaries.csv")), StandardCharsets.UTF_8))) {
            return reader.lines().skip(1).filter(line -> !line.isBlank()).map(line -> (Object[]) line.split(",")).toArray(Object[][]::new);
        }
    }

    @Test(dataProvider = "boundaries", groups = {"api", "regression"})
    public void comparesAmountsAtTheBoundary(String op, String limit, String amount, String expected) {
        RulesApi.saveAndPublish(ruleSet.get(), TestData.definition("APPROVE",
                List.of(TestData.rule("limit", "REVIEW", "amount", op, new BigDecimal(limit)))));
        RulesApi.decide(TestData.newName(), ruleSet.get(), Map.of("amount", new BigDecimal(amount)))
                .then().statusCode(200).body("outcome", equalTo(expected));
    }

    @Test(groups = {"api", "smoke"})
    public void firstMatchingRuleDecides() {
        RulesApi.saveAndPublish(ruleSet.get(), TestData.definition("APPROVE", List.of(
                TestData.rule("first", "DECLINE", "amount", "GT", 100),
                TestData.rule("second", "REVIEW", "amount", "GT", 50))));
        RulesApi.decide(TestData.newName(), ruleSet.get(), Map.of("amount", 200))
                .then().statusCode(200).body("outcome", equalTo("DECLINE"), "ruleId", equalTo("first"));
    }

    @Test(groups = {"api", "regression"})
    public void repeatedRequestKeepsItsFirstAnswerAfterRulesChange() throws Exception {
        String id = TestData.newName();
        RulesApi.saveAndPublish(ruleSet.get(), TestData.definition("APPROVE", List.of()));
        RulesApi.decide(id, ruleSet.get(), Map.of("amount", 10)).then().body("outcome", equalTo("APPROVE"));
        RulesApi.saveAndPublish(ruleSet.get(), TestData.definition("DECLINE", List.of()));
        RulesApi.decide(id, ruleSet.get(), Map.of("amount", 10)).then().statusCode(200).body("outcome", equalTo("APPROVE"), "version", equalTo(1));
        RulesApi.decide(TestData.newName(), ruleSet.get(), Map.of("amount", 10)).then().body("outcome", equalTo("DECLINE"));
        assertEquals(TestData.count("decision", ruleSet.get()), 2, "one stored decision for each request ID");
    }

    @Test(groups = {"api", "regression"})
    public void requestIdCannotBeReusedWithOtherData() {
        String id = TestData.newName();
        RulesApi.saveAndPublish(ruleSet.get(), TestData.definition("APPROVE", List.of()));
        RulesApi.decide(id, ruleSet.get(), Map.of("amount", 10)).then().statusCode(200);
        RulesApi.decide(id, ruleSet.get(), Map.of("amount", 11)).then().statusCode(409);
    }

    @Test(groups = {"api", "regression"})
    public void missingFactIsAnErrorAndStoresNothing() throws Exception {
        RulesApi.saveAndPublish(ruleSet.get(), TestData.definition("APPROVE", List.of(TestData.rule("r", "REVIEW", "amount", "GT", 1))));
        RulesApi.decide(TestData.newName(), ruleSet.get(), Map.of("country", "IN"))
                .then().statusCode(400).body("detail", containsString("amount"));
        assertEquals(TestData.count("decision", ruleSet.get()), 0);
    }

    @Test(groups = {"api", "regression"})
    public void draftHasNoEffectUntilPublishedAndRollbackWorks() {
        RulesApi.saveAndPublish(ruleSet.get(), TestData.definition("APPROVE", List.of()));
        int draft = RulesApi.save(ruleSet.get(), TestData.definition("DECLINE", List.of())).then().statusCode(201).extract().path("version");
        RulesApi.tryVersion(ruleSet.get(), draft, Map.of()).then().body("outcome", equalTo("DECLINE"));
        RulesApi.decide(TestData.newName(), ruleSet.get(), Map.of()).then().body("outcome", equalTo("APPROVE"));
        RulesApi.publish(ruleSet.get(), draft);
        RulesApi.decide(TestData.newName(), ruleSet.get(), Map.of()).then().body("outcome", equalTo("DECLINE"));
        RulesApi.publish(ruleSet.get(), 1);
        RulesApi.decide(TestData.newName(), ruleSet.get(), Map.of()).then().body("outcome", equalTo("APPROVE"));
        RulesApi.versions(ruleSet.get()).then().body("find { it.active }.version", equalTo(1), "size()", equalTo(2));
    }

    @DataProvider(parallel = true)
    public Object[][] badDefinitions() {
        Map<String, Object> good = TestData.rule("r", "REVIEW", "amount", "GT", 1);
        return new Object[][]{
                {"unknown outcome", TestData.definition("MAYBE", List.of())},
                {"duplicate rule name", TestData.definition("APPROVE", List.of(good, good))},
                {"unknown operator", TestData.definition("APPROVE", List.of(TestData.rule("r", "REVIEW", "amount", "ABOUT", 1)))},
                {"text where a number is needed", TestData.definition("APPROVE", List.of(TestData.rule("r", "REVIEW", "amount", "GT", "many")))},
        };
    }

    @Test(dataProvider = "badDefinitions", groups = {"api", "regression"})
    public void invalidRulesAreRejectedAndNotSaved(String name, Map<String, Object> definition) throws Exception {
        RulesApi.save(ruleSet.get(), definition).then().statusCode(400).body("detail", not(emptyOrNullString()));
        assertEquals(TestData.count("rule_version", ruleSet.get()), 0, name);
    }

    @Test(groups = {"api", "regression"})
    public void unknownRuleSetIsNotFound() {
        RulesApi.decide(TestData.newName(), ruleSet.get(), Map.of()).then().statusCode(404);
    }
}
