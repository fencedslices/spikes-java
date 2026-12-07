package example.shop;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.util.stream.Stream;

import example.shop.checkout.OrderPlaced;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.events.core.DefaultEventPublicationRegistry;
import org.springframework.modulith.events.core.EventPublicationRepository;
import org.springframework.modulith.events.core.PublicationTargetIdentifier;

/**
 * Spring Modulith's publication registry takes the time of a publication from the Clock bean.
 * An unstubbed Mockito mock answers null, and storing the publication fails.
 */
class MockedClockTest {

    @Test
    void anUnstubbedClockMockBreaksStoringAPublication() {
        var registry = new DefaultEventPublicationRegistry(mock(EventPublicationRepository.class), mock(Clock.class));

        assertThatIllegalArgumentException()
                .isThrownBy(() -> registry.store(new OrderPlaced(1, 990), Stream.of(PublicationTargetIdentifier.of("payment"))))
                .withMessage("Publication date must not be null!");
    }
}
