package ru.prodom.assistant.ai;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.prodom.assistant.ai.internal.AppSetting;
import ru.prodom.assistant.ai.internal.AppSettingRepository;

import java.util.Set;

/** Какая модель сейчас используется для каждой задачи. Значение из БД важнее значения из конфигурации. */
@Service
public class ModelSettings {

    private final AiProperties props;
    private final AppSettingRepository settings;

    public ModelSettings(AiProperties props, AppSettingRepository settings) {
        this.props = props;
        this.settings = settings;
    }

    public Set<String> availableProviders() {
        return props.providers().keySet();
    }

    @Transactional(readOnly = true)
    public String providerFor(Purpose purpose) {
        return settings.findById(key(purpose)).map(AppSetting::getValue)
                .orElse(purpose == Purpose.ASSISTANT ? props.assistantProvider() : props.verdictProvider());
    }

    public String fallbackProvider() {
        return props.fallbackProvider();
    }

    @Transactional
    public void switchProvider(Purpose purpose, String provider) {
        if (!props.providers().containsKey(provider)) {
            throw new IllegalArgumentException("Неизвестный провайдер: " + provider);
        }
        settings.findById(key(purpose)).ifPresentOrElse(s -> s.setValue(provider),
                () -> settings.save(new AppSetting(key(purpose), provider)));
    }

    private static String key(Purpose purpose) {
        return "ai.provider." + purpose.name().toLowerCase();
    }
}
