package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.UUID;

import org.jmolecules.ddd.types.ValueObject;
import org.jmolecules.event.types.DomainEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

/** The generated classes offer no way to change them, except through the content of a list. */
class ImmutableEventsTest {

    private final OrderCancelled cancelled = new OrderCancelled(UUID.randomUUID(), OrderCancelled.Reason.CUSTOMER,
            new CancelledBy("customer-17"), List.of(new Line("sku-1")));

    @ParameterizedTest
    @ValueSource(classes = {OrderPlaced.class, OrderCancelled.class, CancelledBy.class, Line.class})
    void fieldsArePrivateAndMethodsTakeNoValues(Class<?> type) {
        assertThat(type.getDeclaredFields()).isNotEmpty().allMatch(field -> Modifier.isPrivate(field.getModifiers()));
        assertThat(type.getDeclaredMethods()).filteredOn(method -> !method.getName().equals("equals"))
                .isNotEmpty().extracting(Method::getParameterCount).containsOnly(0);
    }

    @Test
    void theSchemasMarkEventsAndTheirHelperTypes() {
        assertThat(DomainEvent.class).isAssignableFrom(OrderPlaced.class).isAssignableFrom(OrderCancelled.class);
        assertThat(ValueObject.class).isAssignableFrom(CancelledBy.class).isAssignableFrom(Line.class);
        assertThat(List.of(CancelledBy.class, Line.class)).extracting(Class::getPackageName)
                .containsOnly(OrderCancelled.class.getPackageName());
        assertThat(OrderCancelled.Reason.class.getEnclosingClass()).isEqualTo(OrderCancelled.class);
    }

    @Test
    void jacksonReadsAnEventBackWithoutSetters() {
        var mapper = JsonMapper.builder().build();
        assertThat(mapper.readValue(mapper.writeValueAsString(cancelled), OrderCancelled.class)).isEqualTo(cancelled);
    }

    @Test
    void aListMissingFromTheJsonIsEmpty() {
        var event = JsonMapper.builder().build().readValue("{}", OrderCancelled.class);
        assertThat(event.getLines()).isEmpty();
    }

    @Test
    void aListIsOnlyAsImmutableAsTheOneGivenToTheConstructor() {
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> cancelled.getLines().clear());

        var mapper = JsonMapper.builder().build();
        var readBack = mapper.readValue(mapper.writeValueAsString(cancelled), OrderCancelled.class);
        readBack.getLines().clear();
        assertThat(readBack.getLines()).isEmpty();
    }
}
