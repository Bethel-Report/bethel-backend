package com.bethelreport.backend.reportgeneration.services;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.bethelreport.backend.reportgeneration.entities.*;
import com.bethelreport.backend.reportgeneration.message.dtos.GenerationMessage;
import com.bethelreport.backend.reportgeneration.message.publishers.GenerationPublisher;
import com.bethelreport.backend.reportgeneration.repositories.GenerationOutboxRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpException;

class GenerationOutboxRelayTest {
  private final GenerationOutboxRepository repository = mock(GenerationOutboxRepository.class);
  private final GenerationPublisher publisher = mock(GenerationPublisher.class);
  private final GenerationOutboxRelay relay = new GenerationOutboxRelay(repository, publisher);

  @Test
  void retriesFailedRowAndPublishesNextRowInSameBatch() {
    var failed = row(1L);
    var published = row(2L);
    when(repository.findTop50ByPublishedFalseAndNextAttemptAtLessThanEqualOrderByIdAsc(any()))
        .thenReturn(List.of(failed, published));
    doThrow(new AmqpException("broker unavailable")).when(publisher).publish(message(1L));

    var before = LocalDateTime.now();
    relay.publishPending();
    var after = LocalDateTime.now();

    var calls = inOrder(publisher);
    calls.verify(publisher).publish(message(1L));
    calls.verify(publisher).publish(message(2L));
    assertFalse(failed.isPublished());
    assertEquals(1, failed.getAttempts());
    assertFalse(failed.getNextAttemptAt().isBefore(before.plusSeconds(2)));
    assertFalse(failed.getNextAttemptAt().isAfter(after.plusSeconds(2)));
    assertTrue(published.isPublished());
    assertEquals(0, published.getAttempts());
  }

  @Test
  void doesNotPublishWhenNoRowsAreDue() {
    when(repository.findTop50ByPublishedFalseAndNextAttemptAtLessThanEqualOrderByIdAsc(any()))
        .thenReturn(List.of());
    relay.publishPending();
    verifyNoInteractions(publisher);
  }

  private GenerationOutbox row(long id) {
    var row = new GenerationOutbox();
    row.setGenerationRequestId(id);
    row.setBethelId(10L);
    row.setGenerationType(GenerationType.FINANCEIRO);
    row.setFormat(GenerationFormat.PDF);
    row.setPeriodStart(LocalDate.of(2026, 1, 1));
    row.setPeriodEnd(LocalDate.of(2026, 1, 31));
    row.setRecipientEmail("recipient@example.test");
    return row;
  }

  private GenerationMessage message(long id) {
    var row = row(id);
    return new GenerationMessage(id, 10L, row.getGenerationType(), row.getFormat(),
        row.getPeriodStart(), row.getPeriodEnd(), row.getRecipientEmail());
  }
}
