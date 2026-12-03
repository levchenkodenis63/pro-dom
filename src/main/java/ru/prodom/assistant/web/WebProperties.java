package ru.prodom.assistant.web;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Пользователи веб-приложения. Пароль хранится в виде хэша с префиксом алгоритма, например {@code {bcrypt}$2a$10$...}.
 * Хэш можно получить так: {@code htpasswd -bnBC 10 "" пароль | tr -d ':\n'} и дописать префикс {bcrypt}.
 */
@ConfigurationProperties("prodom.web")
public record WebProperties(List<User> users) {

    public WebProperties {
        users = users == null ? List.of() : List.copyOf(users);
    }

    public record User(String username, String password, boolean admin) { }
}
