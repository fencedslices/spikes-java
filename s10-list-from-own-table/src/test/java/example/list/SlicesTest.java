package example.list;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class SlicesTest {

    @Test
    void theSlicesHaveNoCyclesAndNoAccessToEachOthersInternals() {
        ApplicationModules.of(ListApplication.class).verify();
    }
}
