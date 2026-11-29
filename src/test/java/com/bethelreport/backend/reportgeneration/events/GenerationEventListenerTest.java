package com.bethelreport.backend.reportgeneration.events;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.bethelreport.backend.reportgeneration.entities.GenerationFormat;
import com.bethelreport.backend.reportgeneration.entities.GenerationType;
import com.bethelreport.backend.reportgeneration.message.dtos.GenerationMessage;
import com.bethelreport.backend.reportgeneration.message.publishers.GenerationPublisher;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class GenerationEventListenerTest {

  private final GenerationPublisher publisher = mock(GenerationPublisher.class);
  private final GenerationEventListener listener = new GenerationEventListener(publisher);

  @Test
  void publishesMessageToRabbitMqOnEvent() {
    GenerationMessage message = new GenerationMessage(1L, 10L, GenerationType.FINANCEIRO,
        GenerationFormat.PDF, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 30));

    listener.onGenerationRequestCreated(new GenerationRequestCreatedEvent(message));

    verify(publisher).publish(message);
  }
}
