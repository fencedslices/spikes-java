package example.shop;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import example.shop.checkout.OrderPlaced;
import org.jmolecules.ddd.types.ValueObject;
import org.jmolecules.event.types.DomainEvent;
import org.junit.jupiter.api.Test;

/**
 * The generator always adds a public constructor without parameters, which makes an event without values.
 * No class may call it.
 */
class NoEmptyEventTest {

    private static final ArchRule NO_EMPTY_EVENT = noClasses().should().callConstructorWhere(
            describe("it makes an event or value object without values", call -> call.getTarget().getRawParameterTypes().isEmpty()
                    && (call.getTargetOwner().isAssignableTo(DomainEvent.class)
                            || call.getTargetOwner().isAssignableTo(ValueObject.class))));

    /** Breaks the rule on purpose. */
    static class MakesAnEmptyEvent {
        Object make() {
            return new OrderPlaced();
        }
    }

    @Test
    void noMainClassMakesAnEmptyEvent() {
        NO_EMPTY_EVENT.check(new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages("example.shop"));
    }

    @Test
    void aClassThatMakesAnEmptyEventFails() {
        var classes = new ClassFileImporter().importClasses(MakesAnEmptyEvent.class);
        assertThatExceptionOfType(AssertionError.class).isThrownBy(() -> NO_EMPTY_EVENT.check(classes))
                .withMessageContaining("MakesAnEmptyEvent.make()> calls constructor <example.shop.checkout.OrderPlaced.<init>()>");
    }
}
