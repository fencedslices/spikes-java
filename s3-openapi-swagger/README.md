# s3: contract-first HTTP with OpenAPI Generator and Swagger UI

**Question.** Does contract-first HTTP work on Spring Boot 4.2? A hand-written OpenAPI file generates the server interface and models, a hand-written controller implements the interface, and Swagger UI shows the committed file.

**Research it comes from.** The blueprint repository (private for now), `docs/research/r1-openapi-generation.md` (R1: Spring server interfaces and models from OpenAPI) and `docs/research/r4-swagger-ui.md` (R4: Swagger UI serving the committed contract), both researched on 2026-12-05. This spike tries their "Open: only a try can tell" points.

**Run on** 2026-12-05, macOS, OpenJDK 25.0.2, Gradle 9.9.3 (shared wrapper). Re-run on 2026-12-07 after review, adding the browser check in 6, the output in 7 and an HTTP test.

**Overall result: works.** Every sub-question below works as R1 and R4 describe, including Swagger UI rendering the committed file in Chrome (a manual try, see 6). There are four small caveats: the generated code needs springdoc's annotations on the class path (see 1), a Gradle deprecation warning from the generator plugin, a `/v3/api-docs` that differs from the committed file, and a missing required list that the generated record turns into an empty list.

## What is in the spike

| File | What it is |
|---|---|
| `src/main/resources/static/contracts/checkout.yaml` | The hand-written contract (OpenAPI 3.1): `POST /orders`, `GET /orders/{orderId}`. Served as a static resource, so Swagger UI can load it. |
| `build.gradle.kts` | The `openApiGenerate` settings, and `sourceSets.main { java.srcDir(tasks.openApiGenerate) }`. |
| `src/main/java/.../OrdersController.java` | The hand-written `@RestController implements OrdersApi`, with an in-memory map. |
| `src/test/java/.../OrdersApiTest.java` | Both operations, plus 400 cases, through the controller. |
| `src/test/java/.../SwaggerUiTest.java` | Swagger UI with `url`, with `urls[0]`, and with `springdoc.api-docs.enabled=false` (MockMvc). |
| `src/test/java/.../SwaggerUiOverHttpTest.java` | Swagger UI's page, scripts and the contract over real HTTP on a random port. |

Generated code goes to `build/generated/openapi` and is not committed.

## Versions tried, and why

| What | Version | Why |
|---|---|---|
| Java toolchain | 25 | The blueprint's target. Latest LTS. |
| Gradle | 9.9.3 | The shared wrapper of this repository. |
| Spring Boot (`spring-boot-starter-webmvc`, `-validation`, `-webmvc-test`) | 4.2.0 | Latest Boot release on 2026-12-05. It brings Spring Framework 7 and Jackson 3. Imported as a Gradle platform: `platform(SpringBootPlugin.BOM_COORDINATES)`. |
| `org.openapi.generator` Gradle plugin | 7.28.0 | Latest on the Gradle Plugin Portal (2026-11-26), as R1 recommends. The copy on Maven Central stops at 7.14.0, which has neither `useSpringBoot4` nor `useJackson3` nor `useRecords`. |
| springdoc-openapi (`springdoc-openapi-starter-webmvc-ui`) | 3.2.1 | Latest release (2026-11-20), built on Boot 4.2 and Jackson 3, as R4 recommends. Boot does not manage it, so the version is in the catalog. |

All versions are in `gradle/libs.versions.toml`, so Dependabot proposes updates and CI re-runs the spike.

Generator settings, as in R1: `generatorName = "spring"`, `library = "spring-boot"`, `interfaceOnly`, `useSpringBoot4`, `useJackson3`, `useTags`, `skipDefaultInterface`, `hideGenerationTimestamp`, `useRecords` all `true`, `openApiNullable=false`, `cleanupOutput = true`, packages `example.shop.checkout.api` and `example.shop.checkout.api.model`. One setting was added: `configPackage = example.shop.checkout.api.configuration`. Without it the generator writes an `EnumConverterConfiguration` into `org.openapitools.configuration`, which is outside the slice's package, so component scanning does not find it (**manual try**, 2026-12-05: generated without `configPackage` and looked at the output; a build that must produce the wrong package cannot stay in CI).

One change from the plugin's older documentation: in 7.28.0, `inputSpec` and `outputDir` are lazy file properties. Assigning a `String` path fails to compile in the Kotlin DSL (**manual try**, 2026-12-05; a build file that must not compile cannot stay in CI) (`Argument type mismatch: actual type is 'String!', but 'Provider<File>' was expected`). Pass `layout.projectDirectory.file(...)` and `layout.buildDirectory.dir(...)` instead.

## Results

### 1. Generate and compile on Java 25, Spring Framework 7, Jackson 3, Bean Validation: works

`./gradlew --project-dir s3-openapi-swagger compileJava` generated and compiled with no compiler warnings. CI compiles the generated code on every run; what the generated files contain and what the generator logs, below, is a **manual try** (2026-12-05), read in the output and the log; no check reads generated sources or log lines in this build. Generated files: `OrdersApi.java`, `ApiUtil.java`, `configuration/EnumConverterConfiguration.java`, `model/{Order, OrderItem, PlaceOrderRequest, OrderStatus}.java`, plus a `pom.xml`, a `README.md` and `.openapi-generator/` metadata, which the build ignores.

- **Records:** `Order`, `OrderItem` and `PlaceOrderRequest` became `public record`s. `OrderStatus` is an `enum`, as expected. No model stayed a class, so the generator logged no fallback reason. A `--info` run had no line about records. Seeing the fallback log would need a schema that uses oneOf, anyOf or inheritance, which this contract does not have.
- **Bean Validation:** the constraints arrive as `@NotNull`, `@Size(min = 1)`, `@Min(value = 1)` and `List<@Valid OrderItem>` on the record components. The interface has `@Validated`, and `@Valid @RequestBody` on the body.
- **Jackson 3:** the models use `com.fasterxml.jackson.annotation.*`. Jackson 3 kept the annotations package, so this is correct.
- **Swagger annotations:** the generated interface and models import `io.swagger.v3.oas.annotations.*` (`@Operation`, `@Schema`, `@Tag` and others). Only `springdoc-openapi-starter-webmvc-ui` brings them here, so a slice without springdoc does not compile (**manual try**, 2026-12-07: removing the springdoc dependency fails `compileJava`; a build that must not compile cannot stay in CI). A slice that generates code needs springdoc, or `io.swagger.core.v3:swagger-annotations` on its own.
- **Things to know:**
  - The models import `org.springframework.lang.Nullable`, which Spring Framework 7 deprecates in favour of JSpecify. The import is unused, so javac does not warn.
  - The generator logs two notices on every run: `'generateJsonIncludeAnnotations' is not set. Defaulting to false` and the same for `'generateJsonSetterNullsAnnotations'`. Setting both explicitly would silence them.
  - It also logs `OpenAPI 3.1 support is still in beta`.

### 2. Lazy task wiring with `java.srcDir(tasks.openApiGenerate)` and no `dependsOn`: works

The build has no `dependsOn`. `./gradlew --project-dir s3-openapi-swagger compileJava` on a clean build ran `> Task :openApiGenerate` and then `> Task :compileJava`. `srcDir` points at the whole output folder, not at `src/main/java` inside it. That is fine: Gradle compiles every `.java` file under it, and the non-Java files are ignored.

### 3. Configuration cache: works, problem-free and reused

`gradle.properties` sets `org.gradle.configuration-cache=true`.

```
./gradlew --project-dir s3-openapi-swagger clean check   # first run
6 actionable tasks: 6 executed
Configuration cache entry stored.

./gradlew --project-dir s3-openapi-swagger clean check   # second run
Reusing configuration cache.
> Task :openApiGenerate
6 actionable tasks: 6 executed
Configuration cache entry reused.
```

No configuration cache problems were reported. The second run executed `openApiGenerate` from the reused entry. A plain `check` after that is `5 up-to-date` and also reuses the entry.

**Manual try** (2026-12-05) for the reuse and the warning: CI runs one build per job and does not fail on a deprecation. A configuration cache problem would fail CI, because Gradle fails the build on one by default.

There is one Gradle deprecation warning, and it comes from the plugin, not from this build: `The Configuration.setVisible(boolean) method has been deprecated. This is scheduled to be removed in Gradle 11.` The trace (`-Dorg.gradle.deprecation.trace=true`) points at `OpenApiGeneratorPlugin.kt:70`. It does not break anything on Gradle 9. It needs a fixed plugin before Gradle 11.

### 4. Determinism: works

```
./gradlew -q --project-dir s3-openapi-swagger clean openApiGenerate
cp -R s3-openapi-swagger/build/generated/openapi /tmp/gen1
./gradlew -q --project-dir s3-openapi-swagger clean openApiGenerate
cp -R s3-openapi-swagger/build/generated/openapi /tmp/gen2
diff -r /tmp/gen1 /tmp/gen2
```

`diff -r` printed nothing: all 12 files were byte-identical (**manual try**, 2026-12-05: two clean generations compared by hand. A CI check would need a second generation task and a comparison step; the owner decided on 2026-12-07 to leave it out so the spike stays small). `hideGenerationTimestamp=true` keeps dates out. The only version stamp is `Generator version: 7.28.0` in `@Generated`, which changes only with a generator upgrade.

### 5. Test through the hand-written controller: works (MockMvc, with `MockMvcTester`)

`OrdersApiTest` uses `@SpringBootTest` with `@AutoConfigureMockMvc` (in Boot 4 it lives in `org.springframework.boot.webmvc.test.autoconfigure`). It uses Spring Framework 7's AssertJ-based `MockMvcTester`. All 6 tests pass:

- `POST /orders` with one item gives 201, a `Location` header and `"status": "PLACED"`. A `GET` of that `Location` gives 200 with the same `orderId`.
- `GET /orders/{unknown uuid}` gives 404, through `ResponseEntity.ofNullable`.
- These requests give 400: `quantity: 0` (`@Min`), `items: []` (`@Size(min = 1)`), and `/orders/not-a-uuid` (type conversion).
- A body of `{}` also gives 400, but not because of `@NotNull`. The generated `PlaceOrderRequest` record has a compact constructor that replaces a missing list with an empty `ArrayList` (the test asserts `new PlaceOrderRequest(null).items()` is empty), so `@Size(min = 1)` rejects it. A required list without `minItems` would therefore let a missing list through as empty: **manual try** (2026-12-07): with `minItems: 1` removed from the contract, `POST /orders` with `{}` answered 201. A CI test for it would need a second contract and a second generation task; the owner decided on 2026-12-07 to leave it out so the spike stays small. The committed contract keeps `minItems`, and the blueprint should too.

`skipDefaultInterface=true` does what R1 says: the interface methods have no bodies, so a controller that leaves out an operation does not compile (**manual try**, 2026-12-05: a code change that must not compile cannot stay in CI).

### 6. Swagger UI showing the committed file: works

With `springdoc.swagger-ui.url=/contracts/checkout.yaml` in `application.properties`, I checked the running jar (`java -jar build/libs/s3-openapi-swagger.jar`) with curl:

```
/swagger-ui.html                    302 -> /swagger-ui/index.html
/swagger-ui/index.html              200 text/html
/v3/api-docs/swagger-config         200 {"configUrl":"/v3/api-docs/swagger-config",...,"url":"/contracts/checkout.yaml",...}
/swagger-ui/swagger-initializer.js  200  url: "/contracts/checkout.yaml",
/contracts/checkout.yaml            200 application/octet-stream
/v3/api-docs                        200 application/json
```

Since 2026-12-07 `SwaggerUiOverHttpTest` checks the served part over real HTTP on a random port: `/swagger-ui.html` redirects to `/swagger-ui/index.html`, which loads `swagger-ui-bundle.js` and `swagger-initializer.js`; the initializer names `"/contracts/checkout.yaml"`; and the contract is served as `application/octet-stream`, byte for byte.

Swagger UI points at the committed file, and `/v3/api-docs` still exists. `SwaggerUiTest.SingleUrl` asserts this. It also checks that `/contracts/checkout.yaml` returns the committed file byte for byte. The file is served as `application/octet-stream`, because Boot has no YAML mime mapping. The content type does not matter to Swagger UI. **Manual try** for the rendering, because it needs a browser that runs Swagger UI's JavaScript; adding a browser test kit to this build would make the spike much larger, and the owner decided on 2026-12-07 to leave it out. On 2026-12-07 the jar was opened in Google Chrome 158.0.8127.108 in headless mode, which runs Swagger UI's JavaScript like a normal Chrome window:

```
"/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless=new --virtual-time-budget=10000 \
  --screenshot=swagger.png http://localhost:18081/swagger-ui/index.html
```

The page showed the committed contract: the title `Checkout`, badges `1.0.0` and `OAS 3.1`, the description "Places orders and reads them back.", the tag `orders` with `POST /orders` and `GET /orders/{orderId}`, and the four schemas `PlaceOrderRequest`, `OrderItem`, `Order` and `OrderStatus`. Rendering was checked by hand and by eye; no test covers it.

- **`urls[0]` form:** works. `SwaggerUiTest.UrlsList` sets `urls[0].url=/contracts/checkout.yaml` and `urls[0].name=checkout`, with `url` blanked. `swagger-config` then has `"urls":[{"url":"/contracts/checkout.yaml","name":"checkout"}]`. When `url` is left set as well, `swagger-config` carries both `url` and `urls`, and `swagger-initializer.js` still has `url: "/contracts/checkout.yaml"`. In headless Chrome (**manual try**, 2026-12-07, `--dump-dom`, with `--springdoc.swagger-ui.urls[0].url=/contracts/checkout.yaml --springdoc.swagger-ui.urls[0].name=checkout` added to `java -jar`) the page then shows the `urls` form: a "Select a definition" list with the one entry `checkout`, and the `Checkout` contract below it. Leaving `url` unset when using `urls` keeps the configuration plain.
- **`springdoc.api-docs.enabled=false`:** Swagger UI disappears, as R4 expects. `SwaggerUiTest.ApiDocsDisabled` asserts 404 for `/v3/api-docs`, `/v3/api-docs/swagger-config` and `/swagger-ui/index.html`, and the test passes. The committed file stays reachable at `/contracts/checkout.yaml`, because it is a plain static resource. The three-bean workaround from the springdoc FAQ was not tried; R4 recommends keeping the generated docs on anyway.

### 7. How close `/v3/api-docs` is to the committed file: close in structure, different in detail

```
java -jar s3-openapi-swagger/build/libs/s3-openapi-swagger.jar --server.port=18083 &
curl -s localhost:18083/v3/api-docs.yaml
```

Excerpts from the output (**manual try**, 2026-12-07; comparing the two documents in CI is the drift check of research note R5, not this spike):

```
info:
  title: OpenAPI definition
  version: v0
servers:
- url: http://localhost:18083
  description: Generated server url
...
        "400":
          description: The request is not valid.
          content:
            application/json:
              schema:
                $ref: "#/components/schemas/Order"
...
        status:
          type: string
          enum:
          - PLACED
...
          maxItems: 2147483647
          minItems: 1
```

Compared with the committed file:

Same in both: the paths, the operation ids, summaries, tags, the tag description, the path parameter (`string`/`uuid`, required), the request body (required), the required properties, `minLength`, `minimum`, `minItems` and the enum values.

Kinds of differences:

- **`info`:** replaced by springdoc's default (`title: OpenAPI definition`, `version: v0`). The contract's title, version and description are lost.
- **`servers`:** added (`http://localhost:<port>`, "Generated server url").
- **Error responses:** the bodiless `400` and `404` responses get `content: application/json` with the `Order` schema. springdoc copies the method's return type into every response, which is wrong for errors.
- **Enum:** `OrderStatus` is no longer its own component. It is inlined into `Order.status` as `type: string, enum: [...]`, with no `$ref`.
- **Extra bounds:** `@Size(min = 1)` becomes `minLength: 1` plus `maxLength: 2147483647`, and `minItems: 1` plus `maxItems: 2147483647`.
- **Order and quoting:** keys come in a different order (for example `required` after `properties`), and response codes are quoted strings.

So a drift test (R5) cannot compare the two files as text. It needs to ignore `info`, `servers`, the error-response content and the `Integer.MAX_VALUE` bounds, and it must treat an inlined enum and a `$ref` enum as equal.

## How to run

```
./gradlew --project-dir s3-openapi-swagger check
./gradlew --project-dir s3-openapi-swagger bootRun   # then open http://localhost:8080/swagger-ui/index.html
```
