package com.affiliateLink;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
class ModularityTest {

    private final ApplicationModules modules = ApplicationModules.of(AffiliateLinkApplication.class);

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.affiliateLink");

    @Test
    void noModuleAccessesTheInternalsOfAnotherAndThereIsNoCycle() {
        modules.verify();
    }

    @Test
    void theExpectedModulesAreDetected() {
        assertThat(modules.getModuleByName("common")).isPresent();
        assertThat(modules.getModuleByName("profile")).isPresent();
        assertThat(modules.getModuleByName("offer")).isPresent();
        assertThat(modules.getModuleByName("affiliate")).isPresent();
    }

    @Test
    void writesTheModuleDocumentation() {
        // génère target/spring-modulith-docs : diagramme global (PlantUML), un
        // diagramme et un canvas par
        // module (beans exposés, événements publiés et écoutés). Copié ensuite dans
        // docs/modulith (versionné).
        new Documenter(modules)
                .writeModulesAsPlantUml()
                .writeIndividualModulesAsPlantUml()
                .writeModuleCanvases();
    }

       

    @Test
    void offerReactsToAffiliateOnlyThroughEventsInCommon() {
        // US8 : BudgetEpuise vit dans common ; offer ne doit jamais importer affiliate (sinon cycle)
        noClasses().that().resideInAPackage("com.affiliateLink.offer..")
                .should().dependOnClassesThat().resideInAPackage("com.affiliateLink.affiliate..")
                .check(CLASSES);
    }

    @Test
    void profileKnowsNoOtherBusinessModule() {
        noClasses().that().resideInAPackage("com.affiliateLink.profile..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("com.affiliateLink.offer..", "com.affiliateLink.affiliate..")
                .check(CLASSES);
    }
}