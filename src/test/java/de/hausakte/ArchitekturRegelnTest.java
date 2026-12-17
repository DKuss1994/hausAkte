package de.hausakte;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * Architekturregeln der hexagonalen Architektur (ADR-0001).
 * Schlägt eine Regel fehl, schlägt der Build fehl.
 */
@AnalyzeClasses(packages = "de.hausakte", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitekturRegelnTest {

    @ArchTest
    static final ArchRule domaene_kennt_keine_frameworks = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "org.springframework..", "jakarta..", "javax.persistence..",
                    "org.hibernate..", "com.fasterxml..", "tools.jackson..", "org.opencv..",
                    "net.sourceforge.tess4j..")
            .because("der Domänenkern bleibt reines Java (ADR-0001)")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule domaene_kennt_keine_adapter = noClasses()
            .that().resideInAnyPackage("..domain..", "..application..")
            .should().dependOnClassesThat().resideInAPackage("..adapter..")
            .because("Adapter hängen vom Kern ab, nie umgekehrt")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule domaene_kennt_keine_anwendungsschicht = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAPackage("..application..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule keine_zyklen_zwischen_modulen = slices()
            .matching("de.hausakte.(*)..")
            .should().beFreeOfCycles()
            .allowEmptyShould(true);
}
