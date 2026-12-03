package ru.prodom.assistant;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

/** Проверяет, что модули не лезут во внутренности друг друга и нет циклов; генерирует схему модулей. */
class ModularityTests {

    private final ApplicationModules modules = ApplicationModules.of(AssistantApplication.class);

    @Test
    void modulesRespectBoundaries() {
        modules.verify();
    }

    @Test
    void writeDocumentation() {
        // Пишет PlantUML-диаграммы и описание модулей в target/spring-modulith-docs
        new Documenter(modules).writeDocumentation();
    }
}
