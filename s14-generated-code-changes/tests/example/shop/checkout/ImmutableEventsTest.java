package example.shop.checkout;

import static java.util.Comparator.comparing;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

/** The generated classes offer no way to change them. */
class ImmutableEventsTest {

    private final OrderCancelled cancelled = new OrderCancelled(UUID.randomUUID(), OrderCancelled.Reason.CUSTOMER,
            new CancelledBy("customer-17"), List.of(new Line("sku-1")));
    private final OrderPacked packed = new OrderPacked(UUID.randomUUID(), List.of("sku-1"), List.of("sku-2"),
            List.of(new Box(List.of("sku-1"), "box-1")), List.of(List.of("sku-1")));
    private final JsonMapper mapper = JsonMapper.builder().build();

    @ParameterizedTest
    @ValueSource(classes = {OrderPlaced.class, OrderCancelled.class, CancelledBy.class, Line.class, OrderPacked.class, Box.class})
    void onlyTheConstructorForAllValuesSetsThem(Class<?> type) {
        assertThat(type.getConstructors()).singleElement()
                .extracting(Constructor::getParameterCount).isEqualTo(type.getDeclaredFields().length);
        assertThat(type.getDeclaredFields()).isNotEmpty().allMatch(field -> Modifier.isPrivate(field.getModifiers()));
        assertThat(type.getDeclaredMethods()).filteredOn(method -> !method.getName().equals("equals"))
                .isNotEmpty().extracting(Method::getParameterCount).containsOnly(0);
    }

    @Test
    void jacksonReadsAnEventBackWithoutSetters() {
        assertThat(mapper.readValue(mapper.writeValueAsString(cancelled), OrderCancelled.class)).isEqualTo(cancelled);
        assertThat(mapper.readValue(mapper.writeValueAsString(packed), OrderPacked.class)).isEqualTo(packed);
    }

    @ParameterizedTest
    @ValueSource(classes = {OrderCancelled.class, OrderPacked.class, Box.class})
    void anEventKeepsItsOwnCopyOfEachList(Class<?> type) throws Exception {
        var constructor = constructorForAllValues(type);
        var given = Arrays.stream(constructor.getParameterTypes())
                .map(parameter -> parameter == List.class ? new ArrayList<Object>(List.of("given")) : null).toArray();
        var event = constructor.newInstance(given);
        Arrays.stream(given).filter(List.class::isInstance).forEach(list -> ((List<?>) list).clear());

        assertThat(lists(event)).isNotEmpty().allSatisfy(list -> assertThat(list).containsExactly("given"));
    }

    @ParameterizedTest
    @ValueSource(classes = {OrderCancelled.class, OrderPacked.class, Box.class})
    void aMissingListIsEmptyAndNobodyCanChangeIt(Class<?> type) throws Exception {
        var constructor = constructorForAllValues(type);
        var built = constructor.newInstance(new Object[constructor.getParameterCount()]);
        var readBack = mapper.readValue("{}", type);

        assertThat(Stream.concat(lists(built).stream(), lists(readBack).stream())).isNotEmpty().allSatisfy(list -> {
            assertThat(list).isEmpty();
            assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> list.add("added"));
        });
    }

    @Test
    void nobodyCanChangeAListOfAnEventReadBack() throws Exception {
        var readBack = List.of(mapper.readValue(mapper.writeValueAsString(cancelled), OrderCancelled.class),
                mapper.readValue(mapper.writeValueAsString(packed), OrderPacked.class),
                mapper.readValue(mapper.writeValueAsString(packed), OrderPacked.class).getBoxes().getFirst());

        for (var event : readBack) {
            assertThat(lists(event)).isNotEmpty().allSatisfy(list -> assertThatExceptionOfType(
                    UnsupportedOperationException.class).isThrownBy(() -> list.add("added")));
        }
    }

    // No variant copies deeply: a list inside a list stays the caller's.
    @Test
    void aListInsideAListIsNotCopied() {
        var parcel = new ArrayList<>(List.of("sku-1"));
        var event = new OrderPacked(UUID.randomUUID(), null, null, null, List.of(parcel));
        parcel.clear();

        assertThat(event.getParcels().getFirst()).isEmpty();
    }

    private static Constructor<?> constructorForAllValues(Class<?> type) {
        return Arrays.stream(type.getDeclaredConstructors()).max(comparing(Constructor::getParameterCount)).orElseThrow();
    }

    // Reads the list fields directly, so a getter cannot hide what the event holds.
    @SuppressWarnings("unchecked")
    private static List<List<Object>> lists(Object event) throws IllegalAccessException {
        var lists = new ArrayList<List<Object>>();
        for (Field field : event.getClass().getDeclaredFields()) {
            if (field.getType() == List.class) {
                field.setAccessible(true);
                lists.add((List<Object>) field.get(event));
            }
        }
        return lists;
    }
}
