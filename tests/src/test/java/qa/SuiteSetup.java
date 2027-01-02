package qa;

import org.testng.annotations.AfterSuite;
import org.testng.annotations.BeforeSuite;

import static org.testng.Assert.assertEquals;

public class SuiteSetup {
    @BeforeSuite(alwaysRun = true)
    public void startEnvironment() { Environment.start(); }

    /** Fails the run if any test left data behind. */
    @AfterSuite(alwaysRun = true)
    public void checkNothingIsLeftAndStop() throws Exception {
        try {
            for (String table : new String[]{"decision", "active_version", "rule_version"})
                assertEquals(TestData.count(table, TestData.PREFIX + "%"), 0, "Test data left in " + table);
        } finally {
            Environment.stop();
        }
    }
}
