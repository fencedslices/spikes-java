# R6: Browser tests, and stand-ins for absent slices

**Questions.** (a) How do we run browser tests against the Spring Boot app in CI? (b) How do we test a slice when the slices it talks to are absent, using their contracts?

## R6a. Answer: browser tests

Use **Playwright for Java 1.65.2** (2026-12-01) inside a JVM test:
- The app starts with `@SpringBootTest(webEnvironment = RANDOM_PORT)`, and PostgreSQL runs through Testcontainers with `@ServiceConnection`.
- The browser runs on the CI runner itself. On GitHub Actions, install Chromium once per job with Playwright's CLI (`install --with-deps chromium`).
- Do not put the browser in a container. Java has no official Testcontainers Playwright module (the community one is archived), and a browser in a container needs extra steps to reach the app on the host.

**Caution, not confirmed by a try:** Playwright's JUnit extension (`@UsePlaywright`) is marked experimental, and its parent POM builds against JUnit 5.14.1. In microsoft/playwright-java#1854 (closed 2025-10) a maintainer wrote of JUnit 6 support "No immediate plans". Whether it works on JUnit 6.1 anyway is untested. The plain Playwright API does not depend on JUnit, so a small `@BeforeAll`/`@AfterAll` setup is the safe fallback.

| Option | Cost | State |
|---|---|---|
| Playwright Java on the runner + Testcontainers PostgreSQL | Browser download (~280 MB Chromium) | Recommended; official CI recipe |
| Playwright server in a container | Client and server versions must match; host port exposure | Do-it-yourself |
| Testcontainers Selenium 2.0.5 | WebDriver API, weaker auto-waiting | Official module |
| Community Testcontainers Playwright for Java | — | Archived, do not use |

## R6b. Answer: stand-ins for absent slices

**Events (in-process).** The stand-in is the test itself. `@ApplicationModuleTest` starts only the slice under test (bootstrap mode `STANDALONE`), and `scenario.publish(...)` delivers the event the absent producer would send. This works as long as the event class comes from the producer's contract. If events are serialized, add a JSON check: the contract's examples must deserialize into the consumer's class.

**HTTP.** Spring Cloud Contract is no longer maintained:
- Its repository is archived, and it is not part of Spring Cloud 2026.0.0, the train for Spring Boot 4.2. Both checked directly on 2026-12-05: the GitHub repository is marked archived, and the Spring Cloud 2026.0.0 BOM on Maven Central has no Contract entry.
- The Spring team points to its continuation, Stubborn Contract (`sh.stubborn`, 0.2.4). That is a 0.x release built against Boot 4.1; Boot 4.2 support is unconfirmed.

For HTTP stand-ins, use **WireMock** through `wiremock-spring-boot` 4.4.3 (whether it and WireMock 3.13.2 run on Boot 4.2 is unverified), with stubs taken from the producer's contract. Prism needs Node or Docker. HTTP between slices is not part of the design so far: slices talk through events, and HTTP is how the browser reaches the app.

| Need | Option | State |
|---|---|---|
| In-process event stand-in | `@ApplicationModuleTest` + `Scenario.publish(...)` | Spring Modulith 2.2.0 |
| HTTP stubs from a contract | Stubborn Contract 0.2.4 | Active, 0.x, Boot 4.2 unconfirmed |
| HTTP stub runtime | WireMock 3.13.2 / `wiremock-spring-boot` 4.4.3 | Active; open-source edition has no OpenAPI import |
| HTTP stubs from OpenAPI | Prism 5.16.0 | Node or Docker |
| Consumer-driven contracts | Pact JVM 4.7.7 | Active; pact files shared between slices |
| HTTP stubs | Spring Cloud Contract 5.0.3 | Archived; not in the Boot 4.2 train |

## Sources
- Playwright Java releases: https://github.com/microsoft/playwright-java/releases; docs: https://playwright.dev/java/docs/intro, /junit, /ci, /browsers, /docker
- JUnit 6 and Playwright: https://github.com/microsoft/playwright-java/issues/1854
- Testcontainers Selenium: https://java.testcontainers.org/modules/webdriver_containers/; Playwright modules exist for .NET and Node only: https://testcontainers.com/modules/playwright/
- Spring Cloud Contract transition: https://spring.io/blog/2026/07/06/spring-cloud-contract-transition-to-stubbornsh; Spring Cloud 2026.0.0 BOM on Maven Central has no Contract entry
- Stubborn Contract: https://github.com/stubborn-sh/stubborn-contract
- Spring Modulith testing: https://docs.spring.io/spring-modulith/reference/testing.html (2.2.0)
- wiremock-spring-boot: https://github.com/wiremock/wiremock-spring-boot; Pact JVM: https://docs.pact.io/implementation_guides/jvm

## Open: only a try can tell
- Whether `@UsePlaywright` works on JUnit Jupiter 6.1.
- Whether installing Chromium from a Gradle `JavaExec` task works on `ubuntu-latest`.
- Whether `wiremock-spring-boot` 4.4.3 starts on Boot 4.2.
