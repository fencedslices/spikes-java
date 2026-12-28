# s16: No slice calls its own application over HTTP

Run on 2026-12-26 and 2026-12-28.

## Question

Slices exchange only events. Spring Modulith's `verify()` sees Java dependencies, and a call to `http://localhost:8080/payments` has none. Can the build stop one slice from calling another slice of the same application over HTTP, while every Spring HTTP client stays allowed?

Full prevention before the program runs is not possible: the address is a string that may only exist at run time.

## Where it comes from

No research note. [S12](../s12-only-events-cross/) left HTTP calls between slices to code review. S15, a sibling spike, asks the same kind of question about another slice's tables.

## Layout

| Subproject | Holds |
|---|---|
| `checkout` | a slice with a `RestClient` for an outside payment service at `payment.client.base-url`; no WebClient on its class path |
| `payment` | a slice with an HTTP endpoint, `GET /payments/{orderId}`, that another slice could call instead of listening to an event |
| `http-test-guard` | the test hook, one auto-configuration |
| `app` | the application, the structure test and the tests on a real port |

The spike has no database and no events.

## Versions

As in S12: Gradle 9.9.3, Java 25, Spring Boot 4.2.0 (Spring Framework 7.1.0), Spring Modulith 2.2.0, ArchUnit 1.5.1 (the version Modulith brings).

## Result

**Works with limits.** Three checks together; none is complete alone. They are a guard against accidents, not a guarantee: code that means to call its own application can.

- **a. Structure test.** An ArchUnit rule, run by `verify()`: no code of the application builds an HTTP client by hand. Clients come from the injected `RestClient.Builder`, `WebClient.Builder` or `RestTemplateBuilder`. A slice may give such a client its own request factory or connector, for example for its own timeouts.
- **b. Test hook.** An address filter (Spring Boot's `InetAddressFilter`) refuses loopback and any-local addresses (`0.0.0.0`), on any port. The HTTP libraries that Spring Boot configures check it against the addresses a name resolves to. The hook adds it to Spring Boot's `HttpClientSettings` with a `BeanPostProcessor`, combined with a filter the application has; it declares no filter bean of its own. `http-test-guard` lists it as an auto-configuration and the root build adds that module as `testImplementation` to every module, so a `@SpringBootTest` and an `@ApplicationModuleTest` declare nothing. **A client with its own request factory or connector is not filtered**, unless that is built with the injected settings.
- **c. Start-up check.** The `@ConfigurationProperties` record that binds `payment.client.base-url` refuses the hosts `localhost`, `127.0.0.1` and `[::1]` in its constructor, so the application does not start. It compares the text of the host and nothing else.

Run with `./gradlew --project-dir s16-http-no-self-calls check`. It needs no Docker, and a network address other than loopback, for the server that stands in for an outside service.

| # | Observed | Test |
|---|---|---|
| 1 | The application passes the structure check. | `StructureTest.theApplicationPasses` |
| 2 | `RestClient.create()`, `create(String)`, `builder()`, `builder(RestTemplate)`, `WebClient.create()`, `builder()`, `new RestTemplate()`, `new RestTemplateBuilder()`, `HttpClient.newHttpClient()`, `newBuilder()` and the method reference `RestClient::create` fail. | `StructureTest.clientsBuiltByHandFail` |
| 3 | A slice calls a server on an address that is not loopback, with the hook in place. | `CheckoutModuleTest.aSliceCallsAnOutsideAddress` |
| 4 | A slice tested alone, without WebClient on the class path, is refused `127.0.0.1`. | `CheckoutModuleTest.aCallToThisMachineIsRefused` |
| 5 | A `RestClient`, `WebClient` and `RestTemplate` from the builders are refused `127.0.0.1` on the running application. | `SelfCallTest.aRestClientIsRefused`, `aWebClientIsRefused`, `aRestTemplateIsRefused` |
| 6 | `localhost`, `[::1]`, `0.0.0.0` and `localhost.` are refused too. | `SelfCallTest.otherSpellingsOfThisMachineAreRefused` |
| 7 | Clients that Spring makes from interfaces (`@ImportHttpServices`), on a `RestClient` and on a `WebClient`, are refused when called. Their addresses, `spring.http.serviceclient.*.base-url`, are not seen at start-up. | `HttpInterfaceClientTest` |
| 8 | With `payment.client.base-url` on `localhost`, `127.0.0.1` or `[::1]` the application does not start. | `BaseUrlAtStartUpTest` |
| 9 | A test can still call its own application with `RestTestClient.bindToServer()`. | `SelfCallTest.theTestItselfCanCallTheApplicationWithARestTestClient` |
| 10 | A test's `TestRestTemplate` is refused too. | `SelfCallTest.theTestsTestRestTemplateIsRefusedToo` |
| 11 | **Not filtered:** a `RestClient` given its own request factory, or a `WebClient` given its own connector, reaches the application. | `SelfCallTest.anOwnRequestFactoryGetsThrough`, `anOwnConnectorGetsThrough` |
| 12 | A request factory or connector that Spring Boot's builder makes from the injected `HttpClientSettings`, with a read timeout of its own, is filtered. Made without the settings, the factory is not. | `SelfCallTest.aFactoryFromSpringBootsBuilderIsFilteredOnlyWithTheSettings`, `aConnectorFromSpringBootsBuilderWithTheSettingsIsFiltered` |
| 13 | A `RestTemplateBuilder` given its own request factory cannot build in a test with the hook, whatever address it would call. | `SelfCallTest.aRestTemplateWithAnOwnRequestFactoryCannotBeBuilt` |
| 14 | An application with an address filter of its own, declared `@Primary`: a self-call is still refused, and its own filter still applies. | `OwnFilterTest` |
| 15 | A test class that excludes the hook reaches a stand-in service on localhost. | `CheckoutStandInTest` |

The messages of 2 (the first line), 5 and 8:

```
- Method <example.shop.checkout.internal.BuildsClientsByHand.build(org.springframework.web.client.RestTemplate)> calls method <org.springframework.web.client.RestClient.create()> in (BuildsClientsByHand.java:16)
I/O error on GET request for "http://127.0.0.1:<port>/payments/17": Filtered host '127.0.0.1'
Filtered host '127.0.0.1'
payment.client.base-url must not point at this machine: http://localhost:8080
```

The second line is what `RestClient` and `RestTemplate` say where the HTTP library is Reactor Netty's, as in `app`. The third is what `WebClient` says, and `RestClient` with the JDK's library, as in `checkout`: there the message does not name the URL, and the exception is a bare `FilteredHostException`.

**Own timeouts.** Inject Spring Boot's factory builder and settings, change the settings, and build the factory, as result 12 does. The reference documentation of Spring Boot 4.2 shows the same for one client, with `ClientHttpRequestFactoryBuilder.detect()` and settings made anew; settings made anew carry no filter.

```java
var factory = factories.build(settings.withReadTimeout(Duration.ofSeconds(2)));
var client = builder.requestFactory(factory).build();
```

`factories` is the injected `ClientHttpRequestFactoryBuilder<?>`, `settings` the injected `HttpClientSettings`. Timeouts for all clients are `spring.http.clients.*`; HTTP interface clients also have them per group, `spring.http.serviceclient.<group>.connect-timeout` and `read-timeout` (from the reference documentation, not tried).

**Switching the hook off for one test class**, for a stand-in service on localhost (WireMock, a container's HTTP port):

```java
@TestPropertySource(properties = "spring.autoconfigure.exclude=example.httpguard.NoSelfCallsAutoConfiguration")
```

It replaces any `spring.autoconfigure.exclude` of the application for that class. It does not switch off the start-up check: a `payment.client.base-url` on `localhost` still stops the application.

**Why the filter and not own interceptors.** It is Spring Boot's own and it sees addresses, so other spellings of this machine are covered without a list. Interceptors added by a `RestClientCustomizer` would stay on a client with its own request factory; the filter does not.

**Each part is needed** (manual tries): without `isLoopbackAddress()` the tests of results 5 and 6 fail; without `isAnyLocalAddress()` `otherSpellingsOfThisMachineAreRefused` fails; with a filter that refuses everything `aSliceCallsAnOutsideAddress` fails (2026-12-26). With the application's filter replaced by the hook's, or the other way round, one test of `OwnFilterTest` fails; without the exclusion `CheckoutStandInTest` fails (2026-12-28).

**Entry points covered.** `HttpServiceProxyFactory` sits on one of the three clients and needs no rule of its own (reading). Spring Framework 7.1 marks `RestTemplate` and `RestTemplateCustomizer` for removal; `RestTemplate` is still there, so it is covered.

## What it costs

- A stand-in on localhost is refused in tests that use these clients, until the test class excludes the hook.
- A configured address on `localhost`, `127.0.0.1` or `[::1]` stops the application, in tests too: a stand-in's address cannot be passed in through such a property. So does a local stub in development or a proxy beside the application.
- `TestRestTemplate` cannot be used to drive the application; use `RestTestClient`.
- `HttpClient.newBuilder()` is refused even when the client would only be passed to the injected builder.
- A `RestTemplate` with its own request factory fails in every test with the hook (result 13).

## What still escapes, and what is not proven

- A client with its own request factory or connector (result 11).
- The machine's own LAN or VPN address (result 3 uses it), its host name, a service name, or a public name that leads back to the application. A public name that resolves to loopback should be refused by the filter; not tried.
- The structure rule does not name `clientSettings(..)`, `exchangeFunction(..)` or `RestTemplate.setRequestFactory(..)`, each of which can replace what Spring Boot configured (reading, not tried).
- The start-up check accepts `LOCALHOST`, `127.0.0.2`, `localhost.`, `0.0.0.0` and an address without a scheme such as `localhost:8080` (reading, not tried). It covers only a property whose own record carries it, and not `spring.http.serviceclient.*` addresses.
- A client built in a library, or with another HTTP library (`java.net.URL`, OkHttp), or a raw socket.
- A call that no test runs.
- A call whose failure is caught: a `catch` of every exception, a fallback on `RestClientException` or `WebClientException` where the library wraps the refusal, or an event listener, whose exception marks the publication as failed and does not by itself fail the test (reading, not tried).
- `@RestClientTest` gets no hook: its annotation imports only the auto-configurations it lists, and the hook is not among them. Other test slices were not tried. A test without a Spring context has no hook either.
- A `MockRestServiceServer` answers in place of the request factory, so the filter is not asked.
- The structure rule runs in `app`. A slice tested alone runs only Modulith's own `verify()`.
- A call to a server on another machine.

## Own code

Rule: 8 lines in `verifyStructure`. Test hook: one class of 18 lines without imports and comments, a list file of one line and one line in the root build. Start-up check: 5 lines in each client's properties record.

## Recommendation

Use all three, as part of the rule that slices exchange only events, and keep code review for addresses.

### Text for the blueprint's RULES.md

> **2. Slices exchange only events.** A slice never calls another slice's code, reads its tables or calls its own application over HTTP. It keeps its own copy of the data it needs, filled from the other slice's events. Two slices may listen to each other. HTTP clients come from the injected `RestClient.Builder`, `WebClient.Builder` or `RestTemplateBuilder`, and no configured client address is `localhost`, `127.0.0.1` or `[::1]`. A slice that needs its own timeout builds the request factory or connector with Spring Boot's builder from the injected `HttpClientSettings`. This is a guard against accidents, not a guarantee. *Checked by* Spring Modulith's `verify()` with the structure test's ArchUnit rules (use of another slice's code, clients built by hand), a test-only `InetAddressFilter` (calls to loopback that tests run), each client's properties record at start-up, and code review (SQL, other addresses that lead back, a request factory or connector made without the injected settings, code no test runs).
