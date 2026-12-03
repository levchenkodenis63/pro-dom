package ru.prodom.assistant.core;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ru.prodom.assistant.core.internal.DealRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Раз в день находит сделки, которые стоят дольше нормы, и публикует {@link CoreEvents.DealStalled}.
 * О каждом зависании сообщает один раз: повторно — только если по сделке было движение и она зависла снова.
 * Иначе каждая зависшая сделка каждый день запускала бы платный пересчёт вердикта.
 */
@Component
class StallDetector {

    private static final List<DealStage> OPEN = Arrays.stream(DealStage.values()).filter(DealStage::isOpen).toList();

    private final DealRepository deals;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    StallDetector(DealRepository deals, ApplicationEventPublisher events, Optional<Clock> clock) {
        this.deals = deals;
        this.events = events;
        this.clock = clock.orElse(Clock.systemUTC());
    }

    @Scheduled(cron = "${prodom.core.stall-check-cron:0 30 7 * * *}", zone = "${prodom.timezone:Europe/Samara}")
    @Transactional
    void detect() {
        Instant now = clock.instant();
        for (Deal d : deals.findByStageIn(OPEN)) {
            long idle = d.idleDays(now);
            if (idle <= d.getStage().normDays() || d.isStallReported()) continue;
            d.markStallReported(now);
            events.publishEvent(new CoreEvents.DealStalled(d.getId(), d.getClient().getId(), idle));
        }
    }
}
