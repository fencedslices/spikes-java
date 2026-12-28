# s16: No slice calls its own application over HTTP

Run on 2026-12-26.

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
| `http-test-guard` | the test hook, one auto-configuration with one bean |
| `app` | the application, the structure test and the tests on a real port |

The spike has no database and no events.

## Versions

As in S12: Gradle 9.9.3, Java 25, Spring Boot 4.2.0 (Spring Framework 7.1.0), Spring Modulith 2.2.0, ArchUnit 1.5.1 (the version Modulith brings).

## Result

**Works with limits.** Three checks together; none is complete alone.

- **a. Structure test.** An ArchUnit rule, run by `verify()`: no code of the application builds an HTTP client by hand or sets up its connection. Clients come from the injected `RestClient.Builder`, `WebClient.Builder` or `RestTemplateBuilder`, and nothing calls `requestFactory(..)` or `clientConnector(..)` on them.
- **b. Test hook.** One bean of Spring Boot's `InetAddressFilter` refuses loopback and any-local addresses (`0.0.0.0`), on any port. Spring Boot hands it to the HTTP libraries it configures, which check the addresses a name resolves to. `http-test-guard` lists it as an auto-configuration and the root build adds that module as `testImplementation` to every module, so a `@SpringBootTest` and an `@ApplicationModuleTest` declare nothing.
- **c. Start-up check.** The `@ConfigurationProperties` record that binds `payment.client.base-url` refuses the hosts `localhost`, `127.0.0.1` and `[::1]` in its constructor, so the application does not start. It compares the text of the host and nothing else.

Run with `./gradlew --project-dir s16-http-no-self-calls check`. It needs no Docker, and a network address other than loopback, for the server that stands in for an outside service.

| # | Observed | Test |
|---|---|---|
| 1 | The application passes the structure check. | `StructureTest.theApplicationPasses` |
| 2 | `RestClient.create()`, `create(String)`, `builder()`, `builder(RestTemplate)`, `WebClient.create()`, `builder()`, `new RestTemplate()`, `new RestTemplateBuilder()`, `HttpClient.newHttpClient()`, `newBuilder()` the method reference `RestClient::create`, `requestFactory(..)` on `RestClient.Builder` and `RestTemplateBuilder`, and `clientConnector(..)` on `WebClient.Builder` fail. | `StructureTest.clientsBuiltByHandAndOwnConnectionSetupFail` |
| 3 | A slice calls a server on an address that is not loopback, with the hook in place. | `CheckoutModuleTest.aSliceCallsAnOutsideAddress` |
| 4 | A slice tested alone, without WebClient on the class path, is refused `127.0.0.1`. | `CheckoutModuleTest.aCallToThisMachineIsRefused` |
| 5 | A `RestClient`, `WebClient` and `RestTemplate` from the builders are refused `127.0.0.1` on the running application. | `SelfCallTest.aRestClientIsRefused`, `aWebClientIsRefused`, `aRestTemplateIsRefused` |
| 6 | `localhost`, `[::1]`, `0.0.0.0` and `localhost.` are refused too. | `SelfCallTest.otherSpellingsOfThisMachineAreRefused` |
| 7 | Clients that Spring makes from interfaces (`@ImportHttpServices`), on a `RestClient` and on a `WebClient`, are refused when called. Their addresses, `spring.http.serviceclient.*.base-url`, are not seen at start-up. | `HttpInterfaceClientTest` |
| 8 | With `payment.client.base-url` on `localhost`, `127.0.0.1` or `[::1]` the application does not start. | `BaseUrlAtStartUpTest` |
| 9 | A test can still call its own application with `RestTestClient.bindToServer()`. | `SelfCallTest.theTestItselfCanCallTheApplicationWithARestTestClient` |
| 10 | A test's `TestRestTemplate` is refused too. | `SelfCallTest.theTestsTestRestTemplateIsRefusedToo` |
| 11 | The filter alone does not see a `RestClient` with its own request factory or a `WebClient` with its own connector: in a test, which the rule does not read, both reach the application. In application code the rule of result 2 refuses them. | `SelfCallTest.anOwnRequestFactoryGetsThrough`, `anOwnConnectorGetsThrough` |
| 12 | A factory from Spring Boot's `ClientHttpRequestFactoryBuilder` is filtered only when built with the injected `HttpClientSettings`. | `SelfCallTest.aFactoryFromSpringBootsBuilderIsFilteredOnlyWithTheSettings` |
| 13 | A `RestTemplateBuilder` given its own request factory cannot build in a test with the hook, whatever address it would call. | `SelfCallTest.aRestTemplateWithAnOwnRequestFactoryCannotBeBuilt` |

The messages of 2 (the first line), 5 and 8:

```
- Method <example.shop.checkout.internal.BuildsClientsByHand.build(org.springframework.web.client.RestTemplate)> calls method <org.springframework.web.client.RestClient.create()> in (BuildsClientsByHand.java:18)
I/O error on GET request for "http://127.0.0.1:<port>/payments/17": Filtered host '127.0.0.1'
Filtered host '127.0.0.1'
payment.client.base-url must not point at this machine: http://localhost:8080
```

The second line is what `RestClient` and `RestTemplate` say where the HTTP library is Reactor Netty's, as in `app`. The third is what `WebClient` says, and `RestClient` with the JDK's library, as in `checkout`: there the message does not name the URL, and the exception is a bare `FilteredHostException`.

**Why the filter and not own interceptors.** It is Spring Boot's own, it is one bean, and it sees addresses, so other spellings of this machine are covered without a list. Interceptors added by a `RestClientCustomizer` would stay on a client with its own request factory, the filter does not; the structure test refuses that setup instead.

**Each part is needed** (manual tries, 2026-12-26): without `isLoopbackAddress()` the tests of results 5 and 6 fail; without `isAnyLocalAddress()` `otherSpellingsOfThisMachineAreRefused` fails; with a filter that refuses everything `aSliceCallsAnOutsideAddress` fails.

**Entry points covered.** `HttpServiceProxyFactory` sits on one of the three clients and needs no rule of its own (reading). Spring Framework 7.1 marks `RestTemplate` and `RestTemplateCustomizer` for removal; `RestTemplate` is still there, so it is covered.

## What it costs

- A stub on localhost (WireMock, MockWebServer, a container) is refused in tests that use these clients. So is a configured address on localhost at start-up, such as a local stub in development or a proxy beside the application.
- `TestRestTemplate` cannot be used to drive the application; use `RestTestClient`.
- `HttpClient.newBuilder()` is refused even when the client would only be passed to the injected builder.
- Timeouts are set for all clients with `spring.http.clients.*`; pooling has no property and would need an application-wide Spring Boot customizer bean (not tried). A slice cannot set its own connection setup on an injected `RestClient.Builder`.
- HTTP interface clients also have timeouts per group, `spring.http.serviceclient.<group>.connect-timeout` and `read-timeout` (from the reference documentation, not tried).
- An application with an `InetAddressFilter` bean of its own would have two in its tests. Spring Boot asks for one (reading, not tried).

## What still escapes, and what is not proven

- `RestTemplate.setRequestFactory(..)` on a template already built: the structure rule does not name it (reading, not tried).
- The machine's own network address or host name, a service name, or a public name that leads back to the application: the filter refuses only what resolves to a loopback or any-local address, and the start-up check only three literal hosts. A public name that resolves to loopback should be refused by the filter; not tried.
- A client built in a library, or with another HTTP library (`java.net.URL`, OkHttp), or a raw socket.
- A call that no test runs.
- A call whose failure is caught: a `catch` of every exception, a fallback on `RestClientException` or `WebClientException` where the library wraps the refusal, or an event listener, whose exception marks the publication as failed and does not by itself fail the test (reading, not tried).
- Test slices such as `@RestClientTest` do not get the hook: their annotation imports only the auto-configurations it lists, and the hook is not among them. A test without a Spring context has none either.
- A `MockRestServiceServer` answers in place of the request factory, so the filter is not asked.
- The start-up check covers only a property whose own record carries it. Every client needs it, and `spring.http.serviceclient.*` addresses are not checked.
- The structure rule runs in `app`. A slice tested alone runs only Modulith's own `verify()`.
- A call to a server on another machine.

## Own code

Rule: 12 lines in `verifyStructure`. Test hook: one bean of 3 lines in a class of its own, a list file of one line and one line in the root build. Start-up check: 5 lines in each client's properties record.

## Recommendation

Use all three, as part of the rule that slices exchange only events, and keep code review for addresses.

### Text for the blueprint's RULES.md

> **2. Slices exchange only events.** A slice never calls another slice's code, reads its tables or calls its own application over HTTP. It keeps its own copy of the data it needs, filled from the other slice's events. Two slices may listen to each other. HTTP clients come from the injected `RestClient.Builder`, `WebClient.Builder` or `RestTemplateBuilder`, with the request factory or connector that Spring Boot configures, and no configured client address is `localhost`, `127.0.0.1` or `[::1]`. Timeouts are set for all clients with `spring.http.clients.*`; pooling has no property and would need an application-wide Spring Boot customizer bean (not tried). A slice cannot set its own connection setup on an injected `RestClient.Builder`. *Checked by* Spring Modulith's `verify()` with the structure test's ArchUnit rules (use of another slice's code, clients built by hand, own request factories and connectors), a test-only `InetAddressFilter` (calls to loopback that tests run), each client's properties record at start-up, and code review (SQL, other addresses that lead back, code no test runs).
