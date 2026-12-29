# Research notes

Each note answers one research question before anything is built. A note gives the answer, the options compared, the sources with their versions, and what only a try can tell. The notes were checked on 2026-12-05 against Java 25, Spring Boot 4.2.0, Spring Modulith 2.2.0 and Gradle 9.9.3. Later sections carry their own dates.

| Note | Question |
|---|---|
| [R1](r1-openapi-generation.md) | Spring server interfaces and models from OpenAPI |
| [R2](r2-event-class-generation.md) | Java event classes from AsyncAPI without Node |
| [R3](r3-migrations-and-modules.md) | Per-slice migrations, and Gradle subprojects as Spring Modulith modules |
| [R4](r4-swagger-ui.md) | Swagger UI serving the committed contract |
| [R5](r5-contract-compatibility.md) | Contract compatibility checks before merge |
| [R6](r6-browser-tests-and-stand-ins.md) | Browser tests, and stand-ins for absent slices |
| [R7](r7-frontend-tooling.md) | Web components, UI contracts and Storybook from Gradle |
| [R8](r8-gradle-layout.md) | A Gradle layout with as few Kotlin build files as possible |
| [R9](r9-acceptance-and-data-tests.md) | Cucumber acceptance tests and per-slice `@DataJdbcTest` repository tests |
| [R10](r10-startable-slices.md) | Slices with their own configuration, startable alone |
