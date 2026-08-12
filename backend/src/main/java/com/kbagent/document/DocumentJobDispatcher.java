package com.kbagent.document;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@ConditionalOnProperty(name = "kbagent.document.jobs-enabled", havingValue = "true", matchIfMissing = true)
public class DocumentJobDispatcher {

    private static final Logger log = LoggerFactory.getLogger(DocumentJobDispatcher.class);
    private static final int MAX_ATTEMPTS = 5;

    private final DocumentRepository repository;
    private final RabbitTemplate rabbitTemplate;

    public DocumentJobDispatcher(DocumentRepository repository, RabbitTemplate rabbitTemplate) {
        this.repository = repository;
        this.rabbitTemplate = rabbitTemplate;
    }

    @Scheduled(fixedDelayString = "${kbagent.document.dispatch-interval:2000}")
    public void dispatch() {
        for (DocumentJob job : repository.findPendingJobs(20)) {
            try {
                rabbitTemplate.convertAndSend(
                        DocumentMessagingConfiguration.EXCHANGE,
                        DocumentMessagingConfiguration.ROUTING_KEY,
                        new DocumentProcessMessage(job.documentId(), job.processingVersion())
                );
                repository.markJobDispatched(job.id());
            } catch (RuntimeException exception) {
                int attempts = job.attempts() + 1;
                String message = rootMessage(exception);
                if (attempts >= MAX_ATTEMPTS) {
                    repository.markJobFailed(job, message);
                    log.error("Document job {} permanently failed to dispatch", job.id(), exception);
                } else {
                    repository.rescheduleJob(
                            job.id(),
                            attempts,
                            message,
                            Instant.now().plusSeconds(Math.min(60, 1L << attempts))
                    );
                    log.warn("Document job {} dispatch attempt {} failed", job.id(), attempts, exception);
                }
            }
        }
    }

    private String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }
}
