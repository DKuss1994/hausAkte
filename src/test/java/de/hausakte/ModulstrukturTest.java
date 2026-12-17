package de.hausakte;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** Spring Modulith: Module greifen nur über ihre öffentliche API aufeinander zu. */
class ModulstrukturTest {

    @Test
    void modulgrenzen_werden_eingehalten() {
        ApplicationModules.of(HausAkteApplication.class).verify();
    }
}
