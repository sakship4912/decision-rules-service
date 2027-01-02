package qa;

import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.remote.RemoteWebDriver;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;

import java.net.URI;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.util.stream.Stream;

/**
 * Starts a new PostgreSQL, application and Chrome in Docker for each run, on free ports.
 * Testcontainers removes them afterwards, even if the run crashes.
 */
public final class Environment {
    private static final Network NETWORK = Network.newNetwork();
    private static final GenericContainer<?> DB = new GenericContainer<>("postgres:16-alpine")
            .withNetwork(NETWORK).withNetworkAliases("db").withExposedPorts(5432)
            .withEnv("POSTGRES_DB", "rules").withEnv("POSTGRES_USER", "rules").withEnv("POSTGRES_PASSWORD", "rules")
            .waitingFor(Wait.forLogMessage(".*ready to accept connections.*\\n", 2));
    private static final GenericContainer<?> APP = new GenericContainer<>(System.getProperty("app.image", "rules-engine:local"))
            .withNetwork(NETWORK).withNetworkAliases("rules-service").withExposedPorts(8080)
            .withEnv("DB_URL", "jdbc:postgresql://db:5432/rules")
            .dependsOn(DB)
            .waitingFor(Wait.forHttp("/actuator/health/readiness").withStartupTimeout(Duration.ofSeconds(90)));
    private static final GenericContainer<?> CHROME = new GenericContainer<>("selenium/standalone-chrome:latest")
            .withNetwork(NETWORK).withExposedPorts(4444).withSharedMemorySize(1024L * 1024 * 1024)
            .waitingFor(Wait.forHttp("/status").forResponsePredicate(body -> body.replaceAll("\\s", "").contains("\"ready\":true")));

    private Environment() {}

    static void start() {
        Stream.of(APP, CHROME).parallel().forEach(GenericContainer::start);
    }

    static void stop() {
        Stream.of(CHROME, APP, DB).forEach(GenericContainer::stop);
        NETWORK.close();
    }

    static String baseUrl() { return "http://" + APP.getHost() + ":" + APP.getMappedPort(8080); }

    static Connection database() throws SQLException {
        return DriverManager.getConnection("jdbc:postgresql://" + DB.getHost() + ":" + DB.getMappedPort(5432) + "/rules", "rules", "rules");
    }

    static WebDriver browser() throws Exception {
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--headless=new", "--window-size=1280,1400");
        return new RemoteWebDriver(URI.create("http://" + CHROME.getHost() + ":" + CHROME.getMappedPort(4444)).toURL(), options);
    }

    /** The address of the application as the browser container sees it. */
    static String browserUrl() { return "http://rules-service:8080/"; }
}
