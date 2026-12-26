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
| `checkout` | a slice with a `RestClient` for an outside payment service at `payment.client.base-url` |
| `payment` | a slice with an HTTP endpoint, `GET /payments/{orderId}`, that another slice could call instead of listening to an event |
| `http-test-guard` | the test hook, one auto-configuration |
| `app` | the application, the structure test and the tests on a real port |

The spike has no database and no events.

## Versions

As in S12: Gradle 9.9.3, Java 25, Spring Boot 4.2.0 (Spring Framework 7.1.0), Spring Modulith 2.2.0, ArchUnit 1.5.1 (the version Modulith brings).

## Result

**Works with limits.** Three checks together; none is complete alone.

- **a. Structure test.** An ArchUnit rule, run by `verify()`: no code of the application builds an HTTP client by hand. Clients come from the injected `RestClient.Builder`, `WebClient.Builder` or `RestTemplateBuilder`.
- **b. Test hook.** Customizers on those three builders refuse a request to `localhost`, `127.0.0.1` or `::1` on any port, and to the machine's own name or address on the running application's port. It reaches every test because `http-test-guard` lists an auto-configuration and the root build adds it as `testImplementation` to every module: a test declares nothing. A `spring.factories` file or a shared configuration in one module's test resources would not reach the tests of other modules.
- **c. Start-up check.** The `@ConfigurationProperties` record that binds `payment.client.base-url` refuses an address of this machine in its constructor, so the application does not start. No validation library is needed.

Run with `./gradlew --project-dir s16-http-no-self-calls check`. It needs no Docker.

| # | Observed | Test |
|---|---|---|
| 1 | The application passes the structure check. | `StructureTest.theApplicationPasses` |
| 2 | `RestClient.create()` in a slice fails. | `StructureTest.creatingARestClientFails` |
| 3 | `WebClient.create()` in a slice fails. | `StructureTest.creatingAWebClientFails` |
| 4 | `RestClient.builder()`, `builder(RestTemplate)`, `create(String)`, `WebClient.builder()`, `new RestTemplate()`, `new RestTemplateBuilder()`, `HttpClient.newHttpClient()`, `newBuilder()` and the method reference `RestClient::create` fail. | `StructureTest.theOtherWaysByHandFail` |
| 5 | A slice calls an outside address, with the hook in place. | `CheckoutModuleTest` |
| 6 | A `RestClient` from the builder is refused for `localhost`, `127.0.0.1` and `[::1]` on the running application. | `SelfCallTest.aRestClientIsRefused` |
| 7 | The same for a `WebClient`, and for a `RestTemplate`. | `SelfCallTest.aWebClientIsRefused`, `aRestTemplateIsRefused` |
| 8 | The machine's own host name with the application's port is refused. | `SelfCallTest.theMachinesOwnNameWithTheApplicationsPortIsRefused` |
| 9 | The hook applies to a slice tested alone with `@ApplicationModuleTest`. | `CheckoutSelfCallTest` |
| 10 | A client that Spring makes from an interface (`@ImportHttpServices`) is refused when called. Its address, `spring.http.serviceclient.payments.base-url`, is not seen at start-up. | `HttpInterfaceClientTest` |
| 11 | With `payment.client.base-url` on localhost the application does not start. | `BaseUrlAtStartUpTest` |
| 12 | A test can still call its own application with `RestTestClient.bindToServer()`. | `SelfCallTest.theTestItselfCanCallTheApplicationWithARestTestClient` |
| 13 | A test's `TestRestTemplate` is refused too: Spring Boot builds it from the `RestTemplateBuilder`. | `SelfCallTest.theTestsTestRestTemplateIsRefusedToo` |

The messages of 2, 3, 6 (also 7, with the same words) and 11:

```
- Method <example.shop.checkout.internal.CreatesRestClient.client()> calls method <org.springframework.web.client.RestClient.create()> in (CreatesRestClient.java:9)
- Method <example.shop.checkout.internal.CreatesWebClient.client()> calls method <org.springframework.web.reactive.function.client.WebClient.create()> in (CreatesWebClient.java:9)
Refused: a test must not call its own application over HTTP: http://localhost:<port>/payments/17
payment.client.base-url must not point at this machine: http://localhost:8080
```

**Result 5 proves less than a real call.** `MockRestServiceServer` answers in place of the network. It shows that a client from the injected builder sends the request for an outside address through the hook. When the hook was changed to refuse `payments.example.com` too, the test failed (manual try, 2026-12-26). No request left the machine.

**Each part is needed** (manual tries, 2026-12-26): with the auto-configuration list empty, every test of `SelfCallTest` fails except `theTestItselfCanCallTheApplicationWithARestTestClient`; without the `throw` in the properties record, `BaseUrlAtStartUpTest` fails.

**Entry points covered.** `HttpServiceProxyFactory` and `@ImportHttpServices` need no rule of their own: they sit on one of the three clients. Spring Framework 7.1 marks `RestTemplate` and `RestTemplateCustomizer` for removal; they are still there, so both are covered.

## What it costs

- A stub on localhost (WireMock, MockWebServer, a container) is refused in tests that use these clients. So is a configured address on localhost at start-up, such as a local stub in development or a proxy beside the application.
- `TestRestTemplate` cannot be used to drive the application; use `RestTestClient`.
- `HttpClient.newBuilder()` is refused even when the client would only be passed to the injected builder. Settings such as timeouts have to come from Spring Boot's HTTP client settings.

## What still escapes, and what is not proven

- A public host name, a service name or another address of the machine that leads back to the application. The hook knows the machine's own name only with the application's port, and the start-up check knows neither.
- A client built in a library, or with another HTTP library (`java.net.URL`, Apache HttpClient, Reactor Netty's `HttpClient`, OkHttp), or a raw socket.
- A call that no test runs.
- A call whose failure is caught: a `catch` of every exception, or an event listener, whose exception marks the publication as failed and does not by itself fail the test (reading, not tried).
- A test without a Spring context has no hook. Spring Boot's test slices such as `@RestClientTest` were not tried.
- The start-up check covers only a property whose own record carries it. Every client needs it, and `spring.http.serviceclient.*` addresses are not checked.
- The structure rule runs in `app`. A slice tested alone runs only Modulith's own `verify()`.
- A real call to an outside server.

## Own code

Rule: 8 lines in `verifyStructure`. Test hook: one class of 50 lines without imports and comments, a list file of one line and one line in the root build. Start-up check: 5 lines in each client's properties record.

## Recommendation

Use all three, and keep code review for the addresses.

### Text for the blueprint's RULES.md

> **A slice never calls its own application over HTTP.** It reaches another slice through events only.
>
> - HTTP clients come from the injected `RestClient.Builder`, `WebClient.Builder` or `RestTemplateBuilder`. The structure test fails on a client built by hand.
> - Every test runs with a hook that refuses a request to the application's own machine. A test drives the application with `RestTestClient`; a stub server on localhost is not available to these clients.
> - The properties record of each client refuses an address of the application's own machine, so the application does not start.
> - Code review checks every configured address: a public or service name that leads back to the application passes all three checks. It also checks other HTTP libraries and code that no test runs.
