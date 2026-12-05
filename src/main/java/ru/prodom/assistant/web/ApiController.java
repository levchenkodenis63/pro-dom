package ru.prodom.assistant.web;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import ru.prodom.assistant.ai.DirectorAssistant;
import ru.prodom.assistant.ai.VerdictQueries;
import ru.prodom.assistant.ai.VerdictQueries.VerdictView;
import ru.prodom.assistant.core.SalesQueries;
import ru.prodom.assistant.core.SalesViews.ClientCard;
import ru.prodom.assistant.core.SalesViews.ClientSummary;
import ru.prodom.assistant.core.SalesViews.SalesSummary;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** API для трёх экранов из демо: «Ассистент», «Клиенты», «Отдел продаж». */
@RestController
@RequestMapping("/api")
class ApiController {

    record ClientListItem(ClientSummary client, VerdictView verdict) { }
    record ClientDetails(ClientCard card, VerdictView verdict) { }
    record Question(String question, String session) { }
    record Answer(String answer) { }

    private final SalesQueries sales;
    private final VerdictQueries verdicts;
    private final DirectorAssistant assistant;

    ApiController(SalesQueries sales, VerdictQueries verdicts, DirectorAssistant assistant) {
        this.sales = sales;
        this.verdicts = verdicts;
        this.assistant = assistant;
    }

    /** Клиенты с открытыми сделками, сначала самые долгие без движения. */
    @GetMapping("/clients")
    List<ClientListItem> clients() {
        Map<UUID, VerdictView> byClient = verdicts.all().stream()
                .collect(Collectors.toMap(VerdictView::clientId, Function.identity()));
        return sales.openClients().stream()
                .map(c -> new ClientListItem(c, byClient.get(c.id())))
                .toList();
    }

    @GetMapping("/clients/{id}")
    ResponseEntity<ClientDetails> client(@PathVariable UUID id) {
        return ResponseEntity.of(sales.clientCard(id)
                .map(card -> new ClientDetails(card, verdicts.forClient(id).orElse(null))));
    }

    @GetMapping("/sales/summary")
    SalesSummary summary() {
        return sales.summary();
    }

    @PostMapping("/assistant/ask")
    Answer ask(@RequestBody Question q) {
        return new Answer(assistant.ask(q.session(), q.question()));
    }
}
