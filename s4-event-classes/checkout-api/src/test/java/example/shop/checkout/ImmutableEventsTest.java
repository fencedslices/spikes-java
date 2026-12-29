package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jmolecules.ddd.types.ValueObject;
import org.jmolecules.event.types.DomainEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

/** The generated classes offer no way to change them. */
class ImmutableEventsTest {

    private final OrderCancelled cancelled = new OrderCancelled(UUID.randomUUID(), OrderCancelled.Reason.CUSTOMER,
            new CancelledBy("customer-17"), List.of(new Line("sku-1")));
    private final JsonMapper mapper = JsonMapper.builder().build();

    @ParameterizedTest
    @ValueSource(classes = {OrderPlaced.class, OrderCancelled.class, CancelledBy.class, Line.class})
    void onlyTheConstructorForAllValuesSetsThem(Class<?> type) {
        assertThat(type.getConstructors()).singleElement()
                .extracting(Constructor::getParameterCount).isEqualTo(type.getDeclaredFields().length);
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
        assertThat(mapper.readValue(mapper.writeValueAsString(cancelled), OrderCancelled.class)).isEqualTo(cancelled);
    }

    @Test
    void anEventKeepsItsOwnCopyOfAList() {
        var lines = new ArrayList<>(List.of(new Line("sku-1")));
        var event = new OrderCancelled(UUID.randomUUID(), OrderCancelled.Reason.CUSTOMER, new CancelledBy("customer-17"), lines);
        lines.clear();

        assertThat(event.getLines()).containsExactly(new Line("sku-1"));
    }

    @Test
    void nobodyCanChangeAListOfAnEvent() {
        var readBack = mapper.readValue(mapper.writeValueAsString(cancelled), OrderCancelled.class);
        var storedBeforeItHadAny = mapper.readValue("{}", OrderCancelled.class);

        assertThat(storedBeforeItHadAny.getLines()).isEmpty();
        assertThat(List.of(cancelled, readBack, storedBeforeItHadAny)).allSatisfy(event ->
                assertThatExceptionOfType(UnsupportedOperationException.class)
                        .isThrownBy(() -> event.getLines().add(new Line("sku-2"))));
    }
}
