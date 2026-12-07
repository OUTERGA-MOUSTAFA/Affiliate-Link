package com.affiliateLink;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

class ModularityTest {

    private final ApplicationModules modules = ApplicationModules.of(AffiliateLinkApplication.class);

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
        // génère target/spring-modulith-docs : diagramme global (PlantUML) + une fiche
        // par module
        new Documenter(modules)
                .writeModulesAsPlantUml()
                .writeIndividualModulesAsPlantUml()
                .writeModuleCanvases();
    }
}