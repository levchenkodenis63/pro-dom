/**
 * Веб-приложение (интерфейс из демо) и REST API для него.
 * Фронтенд лежит в {@code resources/static}: демо-данные заменяются на вызовы {@code /api/**}.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Web", allowedDependencies = {"core", "ai"})
package ru.prodom.assistant.web;
