package qa;

import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.testng.ITestResult;
import org.testng.annotations.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.hamcrest.Matchers.equalTo;
import static org.testng.Assert.assertEquals;

public class RulesPageTest {
    private WebDriver browser;
    private RulesPage page;

    @BeforeClass(alwaysRun = true)
    public void openBrowser() throws Exception { browser = Environment.browser(); }

    @BeforeMethod(alwaysRun = true)
    public void startFromKnownData() throws Exception {
        TestData.resetPageRules();
        page = new RulesPage(browser).open();
    }

    @AfterMethod(alwaysRun = true)
    public void keepScreenshotOfFailure(ITestResult result) throws Exception {
        if (result.isSuccess()) return;
        Path folder = Files.createDirectories(Path.of("target", "screenshots"));
        Files.write(folder.resolve(result.getName() + ".png"), ((TakesScreenshot) browser).getScreenshotAs(OutputType.BYTES));
    }

    @AfterClass(alwaysRun = true)
    public void closeBrowser() throws Exception {
        TestData.resetPageRules();
        if (browser != null) browser.quit();
    }

    @Test(groups = {"ui", "smoke"})
    public void showsTheLiveVersion() { assertEquals(page.liveVersion(), "1"); }

    @Test(groups = {"ui", "regression"})
    public void triesAVersionOnSampleFacts() {
        page.setSampleFacts("{\"country\": \"XX\", \"amount\": 1, \"accountAgeDays\": 400}").click("Test version 1")
                .expectStatus("DECLINE: Country is blocked");
    }

    @Test(groups = {"ui", "regression"})
    public void savesPublishesAndRollsBack() {
        page.setDefaultOutcome("REVIEW").click("Save draft").expectStatus("Saved draft version 2");
        assertEquals(page.liveVersion(), "1", "a draft is not live");
        page.click("Publish version 2").expectStatus("Version 2 is live");
        assertEquals(page.liveVersion(), "2");
        // The page and the API must agree.
        RulesApi.tryVersion("payments", 2, Map.of("country", "IN", "amount", 1, "accountAgeDays", 400)).then().body("outcome", equalTo("REVIEW"));
        page.click("Publish version 1").expectStatus("Version 1 is live");
        assertEquals(page.liveVersion(), "1");
    }

    @Test(groups = {"ui", "regression"})
    public void explainsAConditionThatIsNotJson() throws Exception {
        page.setFirstCondition("not json").click("Save draft").expectStatus("is not valid JSON");
        assertEquals(TestData.count("rule_version", "payments"), 1, "nothing was saved");
    }
}
