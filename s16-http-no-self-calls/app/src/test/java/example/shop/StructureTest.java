package example.shop;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.type;
import static com.tngtech.archunit.core.domain.JavaAccess.Predicates.target;
import static com.tngtech.archunit.core.domain.properties.HasName.Predicates.nameMatching;
import static com.tngtech.archunit.core.domain.properties.HasOwner.Predicates.With.owner;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.net.http.HttpClient;
import java.util.stream.Stream;

import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.VerificationOptions;
import org.springframework.modulith.core.Violations;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.reactive.function.client.WebClient;

/** No code of the application builds an HTTP client by hand. The test-only classes are left out unless named. */
@SuppressWarnings("removal") // Spring Framework 7.1 deprecates RestTemplate
class StructureTest {

    private static final ImportOption MAIN_ONLY = new ImportOption.DoNotIncludeTests();

    @Test
    void theApplicationPasses() {
        var modules = ApplicationModules.of(ShopApplication.class);
        assertThat(modules.stream().map(module -> module.getIdentifier().toString()))
                .contains("checkout", "payment");

        verifyStructure(modules);
    }

    @Test
    void creatingARestClientFails() {
        assertStructureViolations("CreatesRestClient",
                "- Method <example.shop.checkout.internal.CreatesRestClient.client()> calls method"
                        + " <org.springframework.web.client.RestClient.create()> in (CreatesRestClient.java:9)");
    }

    @Test
    void creatingAWebClientFails() {
        assertStructureViolations("CreatesWebClient",
                "- Method <example.shop.checkout.internal.CreatesWebClient.client()> calls method"
                        + " <org.springframework.web.reactive.function.client.WebClient.create()> in (CreatesWebClient.java:9)");
    }

    @Test
    void theOtherWaysByHandFail() {
        var build = "- Method <example.shop.checkout.internal.OtherWaysByHand.build(org.springframework.web.client.RestTemplate)> ";
        var client = "org.springframework.web.client.";
        assertStructureViolations("OtherWaysByHand",
                build + "calls method <" + client + "RestClient.builder()> in (OtherWaysByHand.java:16)",
                build + "calls method <" + client + "RestClient.builder(" + client + "RestTemplate)> in (OtherWaysByHand.java:17)",
                build + "calls method <" + client + "RestClient.create(java.lang.String)> in (OtherWaysByHand.java:18)",
                build + "calls method <org.springframework.web.reactive.function.client.WebClient.builder()> in (OtherWaysByHand.java:19)",
                build + "calls constructor <" + client + "RestTemplate.<init>()> in (OtherWaysByHand.java:20)",
                build + "calls constructor <org.springframework.boot.restclient.RestTemplateBuilder.<init>"
                        + "([Lorg.springframework.boot.restclient.RestTemplateCustomizer;)> in (OtherWaysByHand.java:21)",
                build + "calls method <java.net.http.HttpClient.newHttpClient()> in (OtherWaysByHand.java:22)",
                build + "calls method <java.net.http.HttpClient.newBuilder()> in (OtherWaysByHand.java:23)",
                build + "references method <" + client + "RestClient.create()> in (OtherWaysByHand.java:24)");
    }

    private static void assertStructureViolations(String testClass, String... lines) {
        var modules = ApplicationModules.of(ShopApplication.class, location -> MAIN_ONLY.includes(location)
                || location.contains("/example/shop/checkout/internal/" + testClass + ".class"));
        assertThatExceptionOfType(Violations.class).isThrownBy(() -> verifyStructure(modules))
                .satisfies(violations -> assertThat(violations.getMessage().lines()).containsExactlyInAnyOrder(lines));
    }

    /** Modulith's verify() plus the rule: clients come from the injected builders, which Spring Boot configures. */
    private static void verifyStructure(ApplicationModules modules) {
        var clientsFromSpringsBuilders = noClasses()
                .should().accessTargetWhere(target(owner(type(RestClient.class).or(type(WebClient.class))))
                        .and(target(nameMatching("create|builder"))))
                .orShould().accessTargetWhere(target(owner(type(RestTemplate.class).or(type(RestTemplateBuilder.class))))
                        .and(target(nameMatching("<init>"))))
                .orShould().accessTargetWhere(target(owner(type(HttpClient.class)))
                        .and(target(nameMatching("newHttpClient|newBuilder"))));
        modules.verify(VerificationOptions.defaults().andAdditionalVerifications(clientsFromSpringsBuilders));
    }
}
