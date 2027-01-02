# Test automation

API and browser tests for the finished application image. Java 21, Selenium, TestNG, REST Assured, Testcontainers.

- **Environment:** each run starts its own PostgreSQL, application and Chrome in Docker, and removes them at the end.
- **Test data:** each API test creates its own rule set, so tests run in parallel. The data is deleted after each test, and the run fails if any is left. Boundary cases come from `src/test/resources/data/boundaries.csv`.
- **Delivery:** `ci.sh` builds the application image, runs the smoke suite, then the regression suite, and stops at the first failure. GitHub Actions runs the same script on every push.

## Run it
Needs Java 21, Maven, Node.js 22 and Docker. From the top folder of the repository:

    tests/ci.sh

Reports are in `tests/target/surefire-reports`; screenshots of failed browser tests are in `tests/target/screenshots`.

25 tests: 21 API and 4 browser. `tests/check_suite.sh` tests the suite itself: it puts six defects into copies of the application, one at a time, and expects the suite to fail each time.
