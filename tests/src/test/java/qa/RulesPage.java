package qa;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

/** Page object: the only class that knows how the page is laid out. Waits for results, never for a fixed time. */
final class RulesPage {
    private static final By STATUS = By.cssSelector("[role=status]");
    private final WebDriver browser;
    private final WebDriverWait wait;

    RulesPage(WebDriver browser) {
        this.browser = browser;
        this.wait = new WebDriverWait(browser, Duration.ofSeconds(10));
    }

    RulesPage open() {
        browser.get(Environment.browserUrl());
        wait.until(ExpectedConditions.numberOfElementsToBeMoreThan(By.tagName("fieldset"), 0));
        return this;
    }

    RulesPage setDefaultOutcome(String outcome) {
        new Select(browser.findElement(By.xpath("//label[contains(., 'If no rule matches')]/select"))).selectByVisibleText(outcome);
        return this;
    }

    RulesPage setSampleFacts(String json) { return type(By.xpath("//label[contains(., 'Sample facts')]/textarea"), json); }

    RulesPage setFirstCondition(String json) { return type(By.xpath("(//fieldset)[1]//textarea"), json); }

    RulesPage click(String button) {
        wait.until(ExpectedConditions.elementToBeClickable(By.xpath("//button[normalize-space()='" + button + "']"))).click();
        return this;
    }

    RulesPage expectStatus(String text) {
        wait.until(ExpectedConditions.textToBePresentInElementLocated(STATUS, text));
        return this;
    }

    String liveVersion() {
        return browser.findElement(By.xpath("//li[strong]")).getText().replaceAll("(?s)^Version (\\d+).*", "$1");
    }

    private RulesPage type(By field, String text) {
        WebElement element = wait.until(ExpectedConditions.visibilityOfElementLocated(field));
        element.clear();
        element.sendKeys(text);
        return this;
    }
}
