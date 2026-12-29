# s4: Event classes generated from a contract, as Spring Modulith events across a compile fence

Run on 2026-12-05. Re-run on 2026-12-07, adding the restart test, the compile-fence test and the same-object test. Re-run on 2026-12-17, with event classes that have no setters. Re-run on 2026-12-19, with the generator rule of spike [S14](../s14-generated-code-changes/) instead of a text replacement.

## Question

Do event classes generated from a contract work as Spring Modulith events across a compile fence, as chosen: an AsyncAPI 3.0 document that references one JSON Schema file per payload, classes generated with jsonschema2pojo, and an API module per slice that consumers depend on? Can the generated classes be such that nobody can change an event after publishing?

## Research it comes from

Research notes dated 2026-12-05:

- [`r2-event-class-generation.md`](../research/r2-event-class-generation.md): generate from the JSON Schema of each payload with jsonschema2pojo 1.3.3 (`annotationStyle = jackson3`). Open: whether it runs on Gradle 9.9.3 with the configuration cache; whether mutable classes are acceptable.
- [`r5-contract-compatibility.md`](../research/r5-contract-compatibility.md): no mature JVM checker for event contracts; add a JUnit test that reads committed sample JSON into the current class.
- [`r3-migrations-and-modules.md`](../research/r3-migrations-and-modules.md): Gradle subprojects as Modulith modules; the compile fence blocks event types, so one option is an API subproject per slice. Open: whether a slice split over an API jar and an implementation jar counts as one module, and whether `verify()` from `app` lists the slices.

## Layout

| Subproject | Holds | Depends on |
|---|---|---|
| `checkout-api` | `contract/events.yaml` (AsyncAPI 3.0.0), `contract/schemas/order-placed.json` and `order-cancelled.json`; generates `OrderPlaced`, `OrderCancelled`, `CancelledBy` and `Line` in `example.shop.checkout` into `build/generated-sources/js2p` | Jackson annotations, Jakarta Validation API, jMolecules events and ddd |
| `checkout` | `example.shop.checkout.internal.Checkout`: publishes `OrderPlaced` with `ApplicationEventPublisher` inside `@Transactional`, and returns the order id | `checkout-api`, `spring-context`, `spring-tx` |
| `payment` | `example.shop.payment.PaymentListener`: `@ApplicationModuleListener`, inserts one row into `payment_received` | `checkout-api` only (its compile classpath has no `checkout`) |
| `app` | `example.shop.ShopApplication`, `application.properties`, the `event_publication` migration, the end-to-end tests | all |
| `build-logic` (included build) | `example.generator.ImmutableEventsRuleFactory`, the generator rule `checkout-api` builds its classes with (see 7) | jsonschema2pojo, `compileOnly` |

The `event_publication` table is created by a **Flyway migration** (`app/src/main/resources/db/migration/V1__event_publication.sql`), with `spring.modulith.events.jdbc.schema-initialization.enabled=false`. The DDL is copied from `spring-modulith-events-jdbc` 2.2.0, `org/springframework/modulith/events/jdbc/schemas/v2/schema-postgresql.sql` (the v2 schema adds `status`, `completion_attempts`, `last_resubmission_date`). `payment_received` comes from `payment/src/main/resources/db/migration/V2__payment_received.sql`; Flyway finds both on the classpath. Plain Flyway, one history: the version numbers only have to differ across the jars here. Per-slice histories are spike S2's subject. Registry settings: `completion-mode=update`, `republish-outstanding-events-on-restart=true`.

## Versions tried, and why

| What | Version | Why |
|---|---|---|
| Gradle | 9.9.3 | The shared wrapper of this repository |
| Java toolchain | 25 | The blueprint's version; current LTS |
| Spring Boot | 4.2.0 | Latest release on 2026-12-05; its BOM is used as a Gradle platform (`platform(SpringBootPlugin.BOM_COORDINATES)`) |
| Spring Modulith | 2.2.0 (BOM) | Latest release on 2026-12-05; `spring-modulith-starter-jdbc` for the registry |
| jsonschema2pojo Gradle plugin (`org.jsonschema2pojo`) | 1.3.3 | Latest release (2026-02-08); the first line, 1.3.x, with `jackson3` annotation style |
| Testcontainers | 2.0.5 | The version Spring Boot 4.2.0 manages (`testcontainers.version` in its BOM) |
| PostgreSQL image | `postgres:18-alpine` | Current major |
| Jackson | 3.1.8 (annotations 2.21) | The version Spring Boot 4.2.0 manages |
| networknt json-schema-validator | 3.0.9 | Latest release (2026-11-03); built on Jackson 3, so it shares Boot's Jackson; used only in a test for sub-question 6 |
| `org.webjars.npm:asyncapi__specs` | 6.11.1 | The official AsyncAPI JSON Schemas (npm `@asyncapi/specs`) as a Maven jar; latest on Maven Central; used only in a test for sub-question 6 |
| jMolecules (`jmolecules-events`, `jmolecules-ddd`) | 2.0.1 | The marker interfaces `DomainEvent` and `ValueObject`, which Spring Modulith 2.2.0 knows; neither the Boot nor the Modulith BOM manages it |

## Results

Run the whole spike with:

```
./gradlew --project-dir s4-event-classes check
```

All 19 tests pass (`ImmutableEventsTest` 8, `OrderPlacedSampleTest` 2, `AsyncApiDocumentTest` 3, `ModularityTest` 2, `EventFlowTest` 1, `RestartRepublishTest` 1, `SameEventObjectTest` 1, `CompileFenceTest` 1; last run 2026-12-19). Nothing is `@Disabled`.

### 1. jsonschema2pojo 1.3.3 with Jackson 3 on Gradle 9.9.3, configuration cache: works

`org.gradle.configuration-cache=true` is set in `gradle.properties`. CI runs one `check` per job, and a configuration cache problem would fail it, because Gradle fails the build on one by default. The reuse below, the warnings and the generated code listed after it are a **manual try** (2026-12-05), read in the output and in the generated class; CI never runs a second build, and no check reads generated sources or warnings. After `clean`, two runs of `check`:

```
$ ./gradlew --project-dir s4-event-classes check
> Task :checkout-api:generateJsonSchema2Pojo
BUILD SUCCESSFUL in 6s
Configuration cache entry stored.
$ ./gradlew --project-dir s4-event-classes check
Reusing configuration cache.
> Task :checkout-api:generateJsonSchema2Pojo UP-TO-DATE
BUILD SUCCESSFUL in 492ms
Configuration cache entry reused.
```

`--warning-mode all` with `--no-configuration-cache --rerun-tasks` shows no deprecation warnings from the plugin. (The only entry in Gradle's problems report is about a `JAVA_HOME` on the machine it was run on, not about the build.)

The plugin is configured in Kotlin DSL through its `jsonSchema2Pojo { }` extension; the annotation style is a string, `setAnnotationStyle("jackson3")`. The generated `OrderPlaced`:

- uses only `com.fasterxml.jackson.annotation.*` (`@JsonInclude(NON_NULL)`, `@JsonPropertyOrder`, `@JsonProperty`, `@JsonPropertyDescription`); Jackson 3 still reads that package, so nothing from `tools.jackson` is needed in `checkout-api`;
- has **no setters**: private fields, getters, and one constructor that takes all values (see 7); no records, and the fields are not `final`;
- has `equals`, `hashCode` and `toString` over all fields (on by default);
- with `includeJsr303Annotations = true` and `useJakartaValidation = true`, carries `@NotNull` on required fields, `@Pattern` for `pattern` and `@DecimalMin` for `minimum`;
- maps `format: uuid` to `java.util.UUID`, `integer` to `Integer`, and `format: date-time` to **`java.util.Date` by default**; `dateTimeType = "java.time.Instant"` fixes that;
- has no `additionalProperties` map, because the schema says `"additionalProperties": false`. Without that line the class would gain an `@JsonAnySetter` map that silently accepts unknown fields.

### 2. One module from two jars: works

`ModularityTest` in `app` runs `ApplicationModules.of(ShopApplication.class)`. Modulith groups by package, not by jar, so `example.shop.checkout.OrderPlaced` from `checkout-api.jar` and `example.shop.checkout.internal.Checkout` from `checkout.jar` form one module `checkout`. Printed output:

```
# Checkout
> Logical name: checkout
> Base package: example.shop.checkout
> Excluded packages: none
> Spring beans:
  o ….internal.Checkout

# Payment
> Logical name: payment
> Base package: example.shop.payment
> Excluded packages: none
> Spring beans:
  o ….PaymentListener
```

The test asserts exactly two modules (`checkout`, `payment`); `OrderPlaced` is in `checkout` and exposed (base package); `Checkout` is in `checkout` and not exposed (`internal`); `payment` depends directly on `checkout`. The test also checks where the two classes come from: `OrderPlaced` from a file ending in `checkout-api.jar`, `Checkout` from one ending in `checkout.jar`. `modules.verify()` passes. The compile fence holds: `./gradlew --project-dir s4-event-classes :payment:dependencies --configuration compileClasspath` lists only `project ':checkout-api'` (**manual try**, 2026-12-05, command output; `CompileFenceTest` below is the CI check). Since 2026-12-07 `CompileFenceTest` in payment checks it in CI: it compiles two probe classes with the JDK's compiler API (`javax.tools.ToolProvider`) against payment's own compile class path, which Gradle hands to the test. One that uses `example.shop.checkout.OrderPlaced` compiles; one that uses `example.shop.checkout.internal.Checkout` fails with `package example.shop.checkout.internal does not exist`. With payment depending on `:checkout` instead, the test fails (**manual try**, 2026-12-07; a broken dependency cannot stay in CI).

### 3. End to end on PostgreSQL: works

`EventFlowTest` (`@SpringBootTest`, PostgreSQL from Testcontainers with `@ServiceConnection`) calls `Checkout.placeOrder(...)`, then waits with Awaitility until `payment_received` has the row, and until the publication in `event_publication` has `status = COMPLETED` and a `completion_date`. The row, printed by the test:

```
event_publication row: {id=544a72b5-…, listener_id=example.shop.payment.PaymentListener.on(example.shop.checkout.OrderPlaced),
  event_type=example.shop.checkout.OrderPlaced,
  serialized_event={"orderId":"6d49e6e1-…","customerId":"customer-17","totalCents":4250,"currency":"EUR","placedAt":"2026-12-05T17:10:38.835662Z"},
  publication_date=2026-12-05 18:10:38.837106, completion_date=2026-12-05 18:10:38.857775,
  status=COMPLETED, completion_attempts=1, last_resubmission_date=2026-12-05 18:10:38.837106}
```

One thing learned (**manual try**, 2026-12-05; the setup it describes is no longer in the code, which uses the fix): a `static @Container` field stops PostgreSQL before Spring closes the context at JVM exit. The registry then tries to reach the database on shutdown and fails (`Invocation of destroy method failed on bean with name 'eventPublicationRegistry': CannotCreateTransactionException`); in the first run the build waited about 30 seconds for Hikari, and a later run showed the error without the same wait. Declaring the container as a `@Bean @ServiceConnection` in a `@TestConfiguration` ties it to the context and removes the wait; the log then ends with `DefaultEventPublicationRegistry : No publications outstanding!`.

The Scenario API was not used. It works for a listener-only module test of `payment`, which publishes `OrderPlaced` itself (spike S7 does this). This test needs both slices in one application, so it uses Awaitility on a full `@SpringBootTest`.

**The event object is shared, so nobody may change it.** Spring hands the listener the same `OrderPlaced` object the publisher created; only a republished event is read back from the stored JSON. A publisher or listener that changed it after publishing would race with the other side. The generated class has no setters and copies its lists, so nobody can, except inside a nested list or a map (see 7). Since 2026-12-07 `SameEventObjectTest` asserts it: a module listener (`@ApplicationModuleListener`) receives an object that `isSameAs` the one published in a transaction.

**Restart republishes an outstanding event: works.** `RestartRepublishTest` starts the application twice against one PostgreSQL container, with `SpringApplicationBuilder`. In the first start it renames `payment_received` away, places an order, and waits until the publication's `status` is `FAILED` (the test asserts the `FAILED` status; the listener's error, `ERROR: relation "payment_received" does not exist`, is a **manual try**, 2026-12-07, read in the test log, because the test does not capture the log). It closes the application and renames the table back. The second start republishes the event, because `republish-outstanding-events-on-restart=true`. The test waits for `COMPLETED` and the payment row:

```
republished after restart: {status=COMPLETED, completion_attempts=2}
```

### 4. Serialization with the registry's Jackson 3 serializer: works

The registry's `EventSerializer` bean is `org.springframework.modulith.events.jackson.JacksonEventSerializer` (the Jackson 3 one; `…events.jackson2.Jackson2EventSerializer` is the Jackson 2 one). It writes the generated class as the plain JSON shown above: property names from `@JsonProperty`, `UUID` as a string, `Instant` as an ISO-8601 string with microseconds. `serializer.deserialize(serialized_event, OrderPlaced.class)` reads it back; the test checks the order id and total.

### 5. The synthetic sample test: works, with a validator for required fields

`checkout-api/src/test/resources/samples/order-placed.v1.json` is a hand-written sample. `OrderPlacedSampleTest` reads it with a Jackson 3 `JsonMapper` (`FAIL_ON_UNKNOWN_PROPERTIES` on) into the current generated class, then checks it with the Jakarta validator (Hibernate Validator from `spring-boot-starter-validation`).

- **Unknown fields**: Jackson fails, once the schema says `"additionalProperties": false` (see 1).
- **Missing required fields**: Jackson alone does **not** fail; it leaves the field `null`. The second test shows this, and shows that the validator reports it through the generated `@NotNull`. Hence the validator step.

Renaming a field in the schema makes the test fail (**manual try**, 2026-12-05: a changed schema cannot stay in CI, because it would break the test that guards it). `currency` was renamed to `currencyCode` in `order-placed.json` (property and `required`), then `./gradlew --project-dir s4-event-classes :checkout-api:test`:

```
OrderPlacedSampleTest > sampleV1StillReadsIntoTheCurrentClass() FAILED
    tools.jackson.databind.exc.UnrecognizedPropertyException at OrderPlacedSampleTest.java:32
```

with the message `Unrecognized property "currency" (class example.shop.checkout.OrderPlaced), not marked as ignorable (5 known properties: "orderId", "customerId", "totalCents", "currencyCode", "placedAt")`. Adding a new required field `channel` instead fails the same test through the validator: `Expecting empty but was: [ConstraintViolationImpl{interpolatedMessage='must not be null', propertyPath=channel, …}]`. Both changes were reverted; the committed schema is the original. (The second test in the class also fails on both changes, because it names the fields; that is expected.)

### 6. Checking the AsyncAPI document on the JVM: works, with a JSON Schema validator

There is no maintained AsyncAPI validator on the JVM. `com.asyncapi:asyncapi-core` (1.0.0-EAP-3, May 2025) only binds documents to Java classes with Jackson 2; it does not check them against the specification. But AsyncAPI publishes its specification as JSON Schema (draft-07), and that schema is on Maven Central as the WebJar `org.webjars.npm:asyncapi__specs`. `AsyncApiDocumentTest` reads `contract/events.yaml` with Jackson's YAML mapper and validates it against `schemas/3.0.0-without-$id.json` with networknt json-schema-validator 3.0.9; `webjars-locator-lite` (managed by Boot) finds the path, so a Dependabot update of the WebJar does not break it. No Node.

The document passes. A copy with `action` removed from the operation and a typo `titel` in `info` fails; `AsyncApiDocumentTest` asserts the `titel` and the `action` messages, and prints all four:

```
/info: property 'titel' is not defined in the schema and the schema does not allow additional properties
/operations/publishOrderPlaced: must be valid to one and only one schema, but 0 are valid
/operations/publishOrderPlaced: required property '$ref' not found
/operations/publishOrderPlaced: required property 'action' not found
```

Limits: this checks the structure only. It does not resolve `$ref`s: `AsyncApiDocumentTest.validatorDoesNotResolveReferences` points the payload at a file that does not exist, and a channel's message at `#/components/messages/Missing`; both documents still pass. The same payload node with a structural error (`$ref: 5`) fails, so the node is checked, only not followed, and it does not apply the semantic rules that the AsyncAPI parser adds. The validator logs one harmless warning, `Unknown keyword example`, for a non-standard keyword in the AsyncAPI schema (**manual try**, 2026-12-05, read in the test log; no check fails on a warning).

### 7. Event classes that nobody can change: works, with generator settings and a generator rule

jsonschema2pojo cannot generate records (reading, `GenerationConfig` as below, and the open request https://github.com/joelittlejohn/jsonschema2pojo/issues/1405). These settings in `checkout-api/build.gradle.kts` make classes without setters instead: `includeSetters = false`, `includeConstructors = true`, `includeAllPropertiesConstructor = true` and `setIncludeConstructorPropertiesAnnotation(true)`. `contract/schemas/order-cancelled.json` adds a nested object, an enum and a list.

- **Only one constructor, for all values, and no way to change them** (`ImmutableEventsTest.onlyTheConstructorForAllValuesSetsThem`): it is the only public constructor, every field is private, and no method except `equals` takes a parameter. The fields are not `final`; the generator has no setting for it, short of an own rule factory (reading, `GenerationConfig` in `jsonschema2pojo-core` 1.3.3 with `javap`).
- **Jackson reads an event back** through that constructor (`ImmutableEventsTest.jacksonReadsAnEventBackWithoutSetters`, and `RestartRepublishTest` for `OrderPlaced` from the registry's table). It finds it through `@ConstructorProperties`, which the setting `setIncludeConstructorPropertiesAnnotation(true)` adds.

**Two things no setting can do**, so a rule of the generator's own does them. jsonschema2pojo lets a build replace its rules with a subclass of its `RuleFactory`, named in the setting `customRuleFactory`. `ImmutableEventsRuleFactory`, copied from spike [S14](../s14-generated-code-changes/) into an included `build-logic` build, changes every constructor the generator writes, before any text is written:

- **The constructor copies its lists** with `List.copyOf`; generated, it would keep the very list it is given. The event keeps its own copy when the publisher changes its list later (`ImmutableEventsTest.anEventKeepsItsOwnCopyOfAList`), and the getter's list refuses changes, also after Jackson has read the event back (`ImmutableEventsTest.nobodyCanChangeAListOfAnEvent`). A list that is missing from the JSON is empty (same test), so an event stored before its list existed can still be read.
- **The constructor without parameters becomes private.** The generator always adds it as public (reading, `ConstructorRule` in `jsonschema2pojo-core` 1.3.3 with `javap`). It would make an event without values, and Jackson does not need it.

The plugin does not treat the rule's code as an input of its task, so `checkout-api/build.gradle.kts` declares the build file's class path as one; otherwise a changed rule leaves the old classes in place (S14).

Without the rule, the tests above fail (**manual try**, 2026-12-19: the `setCustomRuleFactory` line removed, then `./gradlew --project-dir s4-event-classes :checkout-api:test --tests example.shop.checkout.ImmutableEventsTest`):

```
ImmutableEventsTest > onlyTheConstructorForAllValuesSetsThem(Class) > [1] class example.shop.checkout.OrderPlaced FAILED
ImmutableEventsTest > onlyTheConstructorForAllValuesSetsThem(Class) > [2] class example.shop.checkout.OrderCancelled FAILED
ImmutableEventsTest > onlyTheConstructorForAllValuesSetsThem(Class) > [3] class example.shop.checkout.CancelledBy FAILED
ImmutableEventsTest > onlyTheConstructorForAllValuesSetsThem(Class) > [4] class example.shop.checkout.Line FAILED
ImmutableEventsTest > anEventKeepsItsOwnCopyOfAList() FAILED
ImmutableEventsTest > nobodyCanChangeAListOfAnEvent() FAILED
8 tests completed, 6 failed
```

**Limits:**

- **The rule relies on the generated constructor starting with `super()`.** It puts the copies right after that first statement, before the field assignments. [S14's README](../s14-generated-code-changes/README.md#on-a-generator-upgrade-reading) says how that is guarded: by a schema whose first property is a list. S4 has no such schema, so S4's own tests would not notice if the copies landed one statement later; S14's tests would.
- **Only plain lists are covered.** An object whose schema allows further properties gets a map and a public method that changes it; `"additionalProperties": false` prevents that. A list inside a list is copied on the outside only (reading, `List.copyOf`). A list that contains `null` is refused, also when an event is read back (reading, same). A schema array with `uniqueItems` becomes a `Set` and then needs `jackson-databind` to compile, so it fails the build here (**manual try**, 2026-12-17: `package tools.jackson.databind.annotation does not exist`).
- **The test names the classes it checks.** A new event is not checked until someone adds it.
- **The constructor takes values by position**, so two values of the same type can be swapped by mistake. Only for `OrderPlaced` from `Checkout` would a test notice: `EventFlowTest` checks `customerId` and `currency` in the stored JSON. No check covers other events or other callers.

**Markers** (`ImmutableEventsTest.theSchemasMarkEventsAndTheirHelperTypes`): the schema keyword `javaInterfaces` puts jMolecules' `DomainEvent` on an event and `ValueObject` on a nested object. Each nested object, also one inside a list, becomes a top-level class in the event's package, and an enum becomes a nested type of the event.

## Summary

The chosen route works end to end on these versions. The generated classes have no setters. The costs are: a generator rule in an included build makes the constructor copy its lists and the one without parameters private, and relies on the generated constructor starting with `super()` (see 7); the schema must say `"additionalProperties": false` and `dateTimeType` must be set to get a strict class with `java.time`; the sample test needs a Jakarta validator for missing required fields; and the `event_publication` DDL in the Flyway migration is a copy that must follow Modulith's v2 schema when Modulith changes it.
