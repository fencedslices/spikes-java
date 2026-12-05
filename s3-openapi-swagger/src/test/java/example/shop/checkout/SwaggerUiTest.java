package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** Sub-questions 6 and 7: what Swagger UI points at, and what springdoc serves next to it. */
class SwaggerUiTest {

    static final String CONTRACT = "src/main/resources/static/contracts/checkout.yaml";

    /** The single-file form from application.properties: springdoc.swagger-ui.url. */
    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    class SingleUrl {

        @Autowired
        MockMvcTester mvc;

        @Test
        void swaggerUiLoadsAndPointsAtTheCommittedFile() throws Exception {
            assertThat(mvc.get().uri("/swagger-ui/index.html")).hasStatusOk()
                    .bodyText().contains("swagger-ui");
            assertThat(mvc.get().uri("/v3/api-docs/swagger-config")).hasStatusOk()
                    .bodyJson().extractingPath("$.url").isEqualTo("/contracts/checkout.yaml");
            assertThat(mvc.get().uri("/contracts/checkout.yaml")).hasStatusOk()
                    .bodyText().isEqualTo(Files.readString(Path.of(CONTRACT)));
        }

        @Test
        void generatedApiDocsStillExistAndListBothOperations() {
            var docs = mvc.get().uri("/v3/api-docs").exchange();
            assertThat(docs).hasStatusOk();
            assertThat(docs).bodyJson().extractingPath("$.paths['/orders'].post.operationId").isEqualTo("placeOrder");
            assertThat(docs).bodyJson().extractingPath("$.paths['/orders/{orderId}'].get.operationId").isEqualTo("getOrder");
        }
    }

    /** The one-entry-per-slice form: springdoc.swagger-ui.urls[0]. */
    @Nested
    @SpringBootTest(properties = {
            "springdoc.swagger-ui.url=",
            "springdoc.swagger-ui.urls[0].url=/contracts/checkout.yaml",
            "springdoc.swagger-ui.urls[0].name=checkout"})
    @AutoConfigureMockMvc
    class UrlsList {

        @Autowired
        MockMvcTester mvc;

        @Test
        void swaggerUiListsTheCommittedFile() {
            assertThat(mvc.get().uri("/swagger-ui/index.html")).hasStatusOk();
            var config = mvc.get().uri("/v3/api-docs/swagger-config").exchange();
            assertThat(config).bodyJson().extractingPath("$.urls[0].url").isEqualTo("/contracts/checkout.yaml");
            assertThat(config).bodyJson().extractingPath("$.urls[0].name").isEqualTo("checkout");
        }
    }

    /** The research expects Swagger UI to disappear together with the generated docs. */
    @Nested
    @SpringBootTest(properties = "springdoc.api-docs.enabled=false")
    @AutoConfigureMockMvc
    class ApiDocsDisabled {

        @Autowired
        MockMvcTester mvc;

        @Test
        void swaggerUiDisappearsToo() {
            assertThat(mvc.get().uri("/v3/api-docs")).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(mvc.get().uri("/v3/api-docs/swagger-config")).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(mvc.get().uri("/swagger-ui/index.html")).hasStatus(HttpStatus.NOT_FOUND);
            // The committed file is a plain static resource and stays reachable.
            assertThat(mvc.get().uri("/contracts/checkout.yaml")).hasStatusOk();
        }
    }
}
