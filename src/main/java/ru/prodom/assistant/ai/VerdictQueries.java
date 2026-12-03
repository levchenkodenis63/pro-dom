package ru.prodom.assistant.ai;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.prodom.assistant.ai.internal.ClientVerdict;
import ru.prodom.assistant.ai.internal.ClientVerdictRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Чтение вердиктов ИИ для интерфейсов. */
@Service
@Transactional(readOnly = true)
public class VerdictQueries {

    public record VerdictView(UUID clientId, ClientStatus status, String statusTitle, String verdict,
                              String recommendation, Instant updatedAt) { }

    private final ClientVerdictRepository verdicts;

    public VerdictQueries(ClientVerdictRepository verdicts) {
        this.verdicts = verdicts;
    }

    public Optional<VerdictView> forClient(UUID clientId) {
        return verdicts.findById(clientId).map(VerdictQueries::view);
    }

    public List<VerdictView> all() {
        return verdicts.findAll().stream().map(VerdictQueries::view).toList();
    }

    public List<VerdictView> withStatus(ClientStatus status) {
        return verdicts.findByStatus(status).stream().map(VerdictQueries::view).toList();
    }

    private static VerdictView view(ClientVerdict v) {
        return new VerdictView(v.getClientId(), v.getStatus(), v.getStatus().title(), v.getVerdict(),
                v.getRecommendation(), v.getUpdatedAt());
    }
}
