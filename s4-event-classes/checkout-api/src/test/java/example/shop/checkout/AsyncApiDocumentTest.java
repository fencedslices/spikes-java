package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import org.junit.jupiter.api.Test;
import org.webjars.WebJarVersionLocator;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * Checks contract/events.yaml against the official AsyncAPI 3.0.0 JSON Schema, taken from the
 * WebJar of the AsyncAPI specs package, with the networknt JSON Schema validator. No Node.
 */
class AsyncApiDocumentTest {

    private final Schema asyncApi300 = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7)
            .getSchema(getClass().getClassLoader().getResourceAsStream(
                    new WebJarVersionLocator().fullPath("asyncapi__specs", "schemas/3.0.0-without-$id.json")));

    private final JsonNode document = YAMLMapper.builder().build().readTree(Path.of("contract/events.yaml").toFile());

    @Test
    void documentIsValidAsyncApi300() {
        assertThat(asyncApi300.validate(document)).isEmpty();
    }

    @Test
    void validatorCatchesABrokenDocument() {
        var broken = document.deepCopy();
        ((ObjectNode) broken.at("/operations/publishOrderPlaced")).remove("action");
        ((ObjectNode) broken.at("/info")).put("titel", "typo");

        var errors = asyncApi300.validate(broken);
        errors.forEach(System.out::println);
        assertThat(errors).map(Object::toString).anySatisfy(e -> assertThat(e).contains("titel"))
                .anySatisfy(e -> assertThat(e).contains("required property 'action' not found"));
    }

    @Test
    void validatorDoesNotResolveReferences() {
        var missingFile = document.deepCopy();
        ((ObjectNode) missingFile.at("/components/messages/OrderPlaced/payload")).put("$ref", "./schemas/no-such-file.json");
        assertThat(asyncApi300.validate(missingFile)).isEmpty();

        var missingMessage = document.deepCopy();
        ((ObjectNode) missingMessage.at("/channels/orderPlaced/messages/OrderPlaced")).put("$ref", "#/components/messages/Missing");
        assertThat(asyncApi300.validate(missingMessage)).isEmpty();

        // The same node with a structural error fails, so the node is checked, only not followed.
        var wrongType = document.deepCopy();
        ((ObjectNode) wrongType.at("/components/messages/OrderPlaced/payload")).put("$ref", 5);
        assertThat(asyncApi300.validate(wrongType)).isNotEmpty();
    }
}
