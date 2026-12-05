package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.time.Instant;
import java.util.UUID;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * The synthetic sample test: a hand-written sample of each released event version must still
 * deserialize into the current generated class. Jackson rejects unknown fields; the Jakarta
 * validator rejects missing required ones (Jackson alone does not, see the second test).
 */
class OrderPlacedSampleTest {

    private final JsonMapper mapper = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void sampleV1StillReadsIntoTheCurrentClass() throws Exception {
        OrderPlaced event;
        try (InputStream sample = getClass().getResourceAsStream("/samples/order-placed.v1.json")) {
            event = mapper.readValue(sample, OrderPlaced.class);
        }

        assertThat(validator.validate(event)).as("required fields present and valid").isEmpty();
        assertThat(event.getOrderId()).isEqualTo(UUID.fromString("4f9c2a8e-6d1b-4c3e-9a57-2b8f0e1d7c64"));
        assertThat(event.getPlacedAt()).isEqualTo(Instant.parse("2026-12-05T10:15:30.123456Z"));
    }

    @Test
    void jacksonAloneAcceptsAMissingRequiredFieldTheValidatorDoesNot() {
        var event = mapper.readValue("""
                {"orderId": "4f9c2a8e-6d1b-4c3e-9a57-2b8f0e1d7c64", "customerId": "c", "totalCents": 1}
                """, OrderPlaced.class);

        assertThat(validator.validate(event))
                .extracting(violation -> violation.getPropertyPath().toString())
                .containsExactly("currency");
    }
}
