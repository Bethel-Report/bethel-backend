package com.bethelreport.backend.reportgeneration.services;

import com.bethelreport.backend.reportgeneration.entities.GenerationOutbox;
import com.bethelreport.backend.reportgeneration.message.dtos.GenerationMessage;
import com.bethelreport.backend.reportgeneration.message.publishers.GenerationPublisher;
import com.bethelreport.backend.reportgeneration.repositories.GenerationOutboxRepository;
import java.time.LocalDateTime;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
public class GenerationOutboxRelay {
  private final GenerationOutboxRepository repository;
  private final GenerationPublisher publisher;

  public GenerationOutboxRelay(GenerationOutboxRepository repository,
      GenerationPublisher publisher) {
    this.repository = repository;
    this.publisher = publisher;
  }

  @Scheduled(fixedDelayString = "${app.messaging.outbox.poll-ms:1000}")
  @Transactional
  public void publishPending() {
    for (GenerationOutbox row : repository
        .findTop50ByPublishedFalseAndNextAttemptAtLessThanEqualOrderByIdAsc(LocalDateTime.now())) {
      try {
        publisher.publish(toMessage(row));
        row.setPublished(true);
        log.info("event=report.generation.published request_id={}", row.getGenerationRequestId());
      } catch (AmqpException ex) {
        row.setAttempts(row.getAttempts() + 1);
        row.setNextAttemptAt(
            LocalDateTime.now().plusSeconds(Math.min(300, 1L << Math.min(row.getAttempts(), 8))));
        log.warn("Outbox {} falhou; nova tentativa agendada", row.getId(), ex);
      }
    }
  }

  private GenerationMessage toMessage(GenerationOutbox row) {
    return new GenerationMessage(row.getGenerationRequestId(), row.getBethelId(),
        row.getGenerationType(), row.getFormat(), row.getPeriodStart(), row.getPeriodEnd(),
        row.getRecipientEmail());
  }
}
