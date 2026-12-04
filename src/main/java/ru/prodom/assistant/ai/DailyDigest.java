package ru.prodom.assistant.ai;

import org.springframework.stereotype.Service;
import ru.prodom.assistant.core.SalesQueries;
import ru.prodom.assistant.core.SalesViews.SalesSummary;
import ru.prodom.assistant.core.SalesViews.StalledDeal;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Утренняя сводка руководителю. Собирается из данных без вызова модели: дёшево и всегда точно.
 * Вердикты ИИ подмешиваются из уже посчитанных.
 */
@Service
public class DailyDigest {

    private final SalesQueries queries;
    private final VerdictQueries verdicts;

    public DailyDigest(SalesQueries queries, VerdictQueries verdicts) {
        this.queries = queries;
        this.verdicts = verdicts;
    }

    public String build() {
        SalesSummary s = queries.summary();
        List<StalledDeal> stalled = queries.stalledDeals(0);
        long atRisk = verdicts.withStatus(ClientStatus.AT_RISK).size();

        String stalledText = stalled.isEmpty() ? "✅ Зависших сделок нет."
                : stalled.stream().limit(5)
                        .map(d -> "🔴 %s — %s, %d дн. при норме %d (менеджер: %s)"
                                .formatted(d.clientName(), d.stage(), d.idleDays(), d.normDays(), d.managerName()))
                        .collect(Collectors.joining("\n"));

        String stalledMark = s.stalledDeals() > 0 ? "🔴" : "✅";
        String riskMark = atRisk > 0 ? "🔴" : "✅";

        return """
                📊 Доброе утро! Сводка по отделу продаж.

                ✅ Сделок в работе: **%d**
                %s Зависших: **%d**
                %s Под риском потери: **%d**

                📌 Кому позвонить сегодня:
                %s
                """.formatted(s.openDeals(), stalledMark, s.stalledDeals(), riskMark, atRisk, stalledText);
    }
}
