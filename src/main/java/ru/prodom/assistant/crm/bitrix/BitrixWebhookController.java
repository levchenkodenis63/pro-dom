package ru.prodom.assistant.crm.bitrix;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.prodom.assistant.crm.CrmSyncJob;

import java.util.Map;

/**
 * Приёмник исходящих вебхуков Битрикс24 (ONCRMDEALUPDATE, ONCRMACTIVITYADD, ONIMOPENLINEMESSAGEADD и т.п.).
 * На любое событие запускаем досинхронизацию: так проще и надёжнее, чем разбирать каждое событие отдельно.
 */
@RestController
class BitrixWebhookController {

    private static final Logger log = LoggerFactory.getLogger(BitrixWebhookController.class);

    private final BitrixProperties props;
    private final CrmSyncJob sync;
    private final TaskExecutor executor;

    BitrixWebhookController(BitrixProperties props, CrmSyncJob sync,
                            @Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.props = props;
        this.sync = sync;
        this.executor = executor;
    }

    @PostMapping("/webhooks/bitrix")
    ResponseEntity<Void> onEvent(@RequestParam Map<String, String> form) {
        String token = form.get("auth[application_token]");
        if (props.applicationToken() == null || !props.applicationToken().equals(token)) {
            return ResponseEntity.status(403).build();
        }
        log.debug("Событие Битрикс24: {}", form.get("event"));
        executor.execute(sync::syncNow);
        return ResponseEntity.ok().build();
    }
}
