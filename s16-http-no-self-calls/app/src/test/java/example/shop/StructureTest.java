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
    void clientsBuiltByHandFail() {
        var modules = ApplicationModules.of(ShopApplication.class, location -> MAIN_ONLY.includes(location)
                || location.contains("/example/shop/checkout/internal/BuildsClientsByHand.class"));
        var build = "- Method <example.shop.checkout.internal.BuildsClientsByHand.build(org.springframework.web.client.RestTemplate)> ";
        var client = "org.springframework.web.client.";
        var reactive = "org.springframework.web.reactive.function.client.";

        assertThatExceptionOfType(Violations.class).isThrownBy(() -> verifyStructure(modules))
                .satisfies(violations -> assertThat(violations.getMessage().lines()).containsExactlyInAnyOrder(
                        build + "calls method <" + client + "RestClient.create()> in (BuildsClientsByHand.java:16)",
                        build + "calls method <" + reactive + "WebClient.create()> in (BuildsClientsByHand.java:17)",
                        build + "calls method <" + client + "RestClient.create(java.lang.String)> in (BuildsClientsByHand.java:18)",
                        build + "calls method <" + client + "RestClient.builder()> in (BuildsClientsByHand.java:19)",
                        build + "calls method <" + client + "RestClient.builder(" + client + "RestTemplate)> in (BuildsClientsByHand.java:20)",
                        build + "calls method <" + reactive + "WebClient.builder()> in (BuildsClientsByHand.java:21)",
                        build + "calls constructor <" + client + "RestTemplate.<init>()> in (BuildsClientsByHand.java:22)",
                        build + "calls constructor <org.springframework.boot.restclient.RestTemplateBuilder.<init>"
                        + "([Lorg.springframework.boot.restclient.RestTemplateCustomizer;)> in (BuildsClientsByHand.java:23)",
                        build + "calls method <java.net.http.HttpClient.newHttpClient()> in (BuildsClientsByHand.java:24)",
                        build + "calls method <java.net.http.HttpClient.newBuilder()> in (BuildsClientsByHand.java:25)",
                        build + "references method <" + client + "RestClient.create()> in (BuildsClientsByHand.java:26)"));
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
