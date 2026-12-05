package com.bethelreport.backend.reportgeneration.message.consumers;

import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.mockito.Mockito.*;

import com.bethelreport.backend.reportgeneration.entities.GenerationStatus;
import com.bethelreport.backend.reportgeneration.message.dtos.GenerationResultMessage;
import com.bethelreport.backend.reportgeneration.services.GenerationService;
import org.junit.jupiter.api.Test;

class GenerationResultConsumerTest {
  private final GenerationService service = mock(GenerationService.class);
  private final GenerationResultConsumer consumer = new GenerationResultConsumer(service);

  @Test
  void forwardsWorkerStatusesAndTheirPayload() {
    consumer.consume(new GenerationResultMessage(1L, "PROCESSING", null, null));
    consumer.consume(new GenerationResultMessage(2L, "COMPLETED", "reports/result", null));
    consumer.consume(new GenerationResultMessage(3L, "FAILED", null, "worker error"));

    var calls = inOrder(service);
    calls.verify(service).updateStatus(1L, GenerationStatus.PROCESSING, null, null);
    calls.verify(service).updateStatus(2L, GenerationStatus.COMPLETED, "reports/result", null);
    calls.verify(service).updateStatus(3L, GenerationStatus.FAILED, null, "worker error");
  }

  @Test
  void rejectsUnknownWorkerStatusBeforeUpdating() {
    assertThrowsExactly(IllegalArgumentException.class,
        () -> consumer.consume(new GenerationResultMessage(1L, "UNKNOWN", null, null)));
    verifyNoInteractions(service);
  }
}
