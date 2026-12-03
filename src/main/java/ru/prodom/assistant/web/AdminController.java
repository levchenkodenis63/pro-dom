package ru.prodom.assistant.web;

import org.springframework.web.bind.annotation.*;
import ru.prodom.assistant.ai.ModelSettings;
import ru.prodom.assistant.ai.Purpose;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/** Переключение моделей без передеплоя. Доступно только администраторам. */
@RestController
@RequestMapping("/api/admin/models")
class AdminController {

    private final ModelSettings settings;

    AdminController(ModelSettings settings) {
        this.settings = settings;
    }

    @GetMapping
    Map<String, Object> current() {
        Map<Purpose, String> active = new EnumMap<>(Purpose.class);
        for (Purpose p : Purpose.values()) active.put(p, String.valueOf(settings.providerFor(p)));
        Set<String> available = settings.availableProviders();
        return Map.of("active", active, "available", available, "fallback", String.valueOf(settings.fallbackProvider()));
    }

    @PutMapping("/{purpose}")
    void switchModel(@PathVariable Purpose purpose, @RequestBody Map<String, String> body) {
        settings.switchProvider(purpose, body.get("provider"));
    }
}
