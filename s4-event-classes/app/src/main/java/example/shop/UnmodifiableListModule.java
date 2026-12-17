package example.shop;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Component;
import tools.jackson.databind.BeanDescription;
import tools.jackson.databind.DeserializationConfig;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.deser.ValueDeserializerModifier;
import tools.jackson.databind.deser.std.StdConvertingDeserializer;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.type.CollectionType;
import tools.jackson.databind.util.Converter;
import tools.jackson.databind.util.StdConverter;

/**
 * Jackson reads every List as an unmodifiable one, and a List that is missing from the JSON as an empty one.
 * The event registry's JsonMapper takes every Jackson module that is a bean.
 */
@Component
class UnmodifiableListModule extends SimpleModule {

    UnmodifiableListModule() {
        setDeserializerModifier(new ValueDeserializerModifier() {
            @Override
            public ValueDeserializer<?> modifyCollectionDeserializer(DeserializationConfig config, CollectionType type,
                    BeanDescription.Supplier description, ValueDeserializer<?> deserializer) {
                // Jackson has already chosen ArrayList for a field declared as List.
                return type.hasRawClass(ArrayList.class)
                        ? new UnmodifiableListDeserializer(new ToUnmodifiable(), type, deserializer) : deserializer;
            }
        });
    }

    private static class ToUnmodifiable extends StdConverter<Object, List<?>> {
        @Override
        public List<?> convert(Object list) {
            return Collections.unmodifiableList((List<?>) list);
        }
    }

    private static class UnmodifiableListDeserializer extends StdConvertingDeserializer<List<?>> {

        UnmodifiableListDeserializer(Converter<Object, List<?>> converter, JavaType type, ValueDeserializer<?> deserializer) {
            super(converter, type, deserializer);
        }

        @Override
        protected StdConvertingDeserializer<List<?>> withDelegate(Converter<Object, List<?>> converter, JavaType type,
                ValueDeserializer<?> deserializer) {
            return new UnmodifiableListDeserializer(converter, type, deserializer);
        }

        @Override
        public Object getAbsentValue(DeserializationContext context) {
            return List.of();
        }
    }
}
