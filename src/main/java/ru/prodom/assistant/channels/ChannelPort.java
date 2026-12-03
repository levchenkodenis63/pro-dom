package ru.prodom.assistant.channels;

import ru.prodom.assistant.core.ImportCommands.ImportedInteraction;

import java.time.Instant;
import java.util.List;

/** Канал связи с клиентами, подключённый напрямую (мессенджер, телефония). Реализаций пока нет. */
public interface ChannelPort {

    String name();

    List<ImportedInteraction> fetchSince(Instant since);
}
