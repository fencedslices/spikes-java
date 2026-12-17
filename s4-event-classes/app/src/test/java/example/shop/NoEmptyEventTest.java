package example.shop;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.function.Supplier;

import com.tngtech.archunit.core.domain.AccessTarget.CodeUnitAccessTarget;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaConstructor;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import example.shop.checkout.CancelledBy;
import example.shop.checkout.OrderPlaced;
import org.jmolecules.ddd.types.ValueObject;
import org.jmolecules.event.types.DomainEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The generator always adds a public constructor without parameters, which makes an event without values.
 * No class may call it.
 */
class NoEmptyEventTest {

    private static final ArchRule NO_EMPTY_EVENT = noClasses().should().accessTargetWhere(
            describe("it is the empty constructor of an event or value object", NoEmptyEventTest::isEmptyConstructor));

    private static boolean isEmptyConstructor(JavaAccess<?> access) {
        return access.getTarget() instanceof CodeUnitAccessTarget target
                && target.getName().equals(JavaConstructor.CONSTRUCTOR_NAME) && target.getRawParameterTypes().isEmpty()
                && (target.getOwner().isAssignableTo(DomainEvent.class) || target.getOwner().isAssignableTo(ValueObject.class));
    }

    /** Both break the rule on purpose. */
    static class CallsTheEmptyConstructor {
        Object make() {
            return new OrderPlaced();
        }
    }

    static class RefersToTheEmptyConstructor {
        Supplier<CancelledBy> make() {
            return CancelledBy::new;
        }
    }

    @Test
    void noMainClassMakesAnEmptyEvent() {
        NO_EMPTY_EVENT.check(new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages("example.shop"));
    }

    @ParameterizedTest
    @ValueSource(classes = {CallsTheEmptyConstructor.class, RefersToTheEmptyConstructor.class})
    void aClassThatUsesTheEmptyConstructorFails(Class<?> type) {
        var classes = new ClassFileImporter().importClasses(type);
        assertThatExceptionOfType(AssertionError.class).isThrownBy(() -> NO_EMPTY_EVENT.check(classes))
                .withMessageMatching("(?s).*constructor <example\\.shop\\.checkout\\.(OrderPlaced|CancelledBy)\\.<init>\\(\\)>.*");
    }
}
